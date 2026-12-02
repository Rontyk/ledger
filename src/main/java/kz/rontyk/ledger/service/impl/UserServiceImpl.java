package kz.rontyk.ledger.service.impl;

import kz.rontyk.ledger.entities.User;
import kz.rontyk.ledger.exception.DbNotFoundException;
import kz.rontyk.ledger.repository.UserRepository;
import kz.rontyk.ledger.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    @Override
    public User findOrCreateUserByKeycloakId(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null) throw new DbNotFoundException(HttpStatus.NOT_FOUND.getReasonPhrase(), "There is now such user");
        UUID keycloakId = UUID.fromString(subject);
        Optional<User> user = userRepository.findByKeycloakId(keycloakId);
        if (user.isPresent()) return HttpStatus.OK;
        User newUser = new User();
        newUser.setKeycloakId(keycloakId);
        newUser.setName(jwt.getClaimAsString("given_name"));
        newUser.setPhone(jwt.getClaimAsString("phone"));
        newUser.setSurname(jwt.getClaimAsString("family_name"));
        userRepository.save(newUser);
        return newUser;
    }

    @Override
    public User findUserByKeycloakId(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null) throw new DbNotFoundException(HttpStatus.NOT_FOUND.getReasonPhrase(), "There is now such user");
        UUID keycloakId = UUID.fromString(subject);
        return userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new DbNotFoundException(HttpStatus.NOT_FOUND.getReasonPhrase(), "There is now such user"));
    }
}
