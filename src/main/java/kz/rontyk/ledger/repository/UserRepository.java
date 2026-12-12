package kz.rontyk.ledger.repository;

import kz.rontyk.ledger.entities.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByKeycloakId(UUID keycloakId);
    Optional<User> findByPhone(String phone);
    List<User> findByWalletIdIn(Set<Long> ids);
}
