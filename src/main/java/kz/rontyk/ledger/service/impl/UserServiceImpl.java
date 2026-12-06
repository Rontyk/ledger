package kz.rontyk.ledger.service.impl;

import kz.rontyk.ledger.dto.response.UserResponse;
import kz.rontyk.ledger.entities.User;
import kz.rontyk.ledger.exception.PhoneAlreadyTakenException;
import kz.rontyk.ledger.exception.UserNotFoundException;
import kz.rontyk.ledger.repository.UserRepository;
import kz.rontyk.ledger.security.KeycloakProfile;
import kz.rontyk.ledger.service.RegistrationResult;
import kz.rontyk.ledger.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    // Без @Transactional специально: после ошибки UNIQUE Postgres не дает выполнить
    // ни одного запроса в той же транзакции, а в catch нужно перечитать юзера.
    // Каждый вызов репозитория идет в своей транзакции.
    @Override
    public RegistrationResult activate(KeycloakProfile profile) {
        var existing = userRepository.findByKeycloakId(profile.keycloakId());
        if (existing.isPresent()) {
            return new RegistrationResult(UserResponse.from(syncPhone(existing.get(), profile.phone())), false);
        }
        try {
            User user = userRepository.saveAndFlush(User.create(
                    profile.keycloakId(), profile.name(), profile.surname(), profile.phone()));
            return new RegistrationResult(UserResponse.from(user), true);
        } catch (DataIntegrityViolationException e) {
            // Либо параллельный запрос с тем же sub успел создать юзера раньше нас,
            // либо этот телефон уже занят другим юзером.
            return userRepository.findByKeycloakId(profile.keycloakId())
                    .map(user -> new RegistrationResult(UserResponse.from(user), false))
                    .orElseThrow(() -> new PhoneAlreadyTakenException("Phone is already registered"));
        }
    }

    // Телефон живет в Keycloak, у нас копия. Если юзер сменил номер там,
    // обновляем его при следующей активации. Новый номер может оказаться
    // занятым, тогда 409, а в базе остается старый.
    private User syncPhone(User user, String phoneFromToken) {
        if (phoneFromToken.equals(user.getPhone())) {
            return user;
        }
        user.changePhone(phoneFromToken);
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new PhoneAlreadyTakenException("Phone is already registered");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getByKeycloakId(UUID keycloakId) {
        return userRepository.findByKeycloakId(keycloakId)
                .map(UserResponse::from)
                .orElseThrow(() -> new UserNotFoundException("Profile is not activated, call POST /api/me first"));
    }
}
