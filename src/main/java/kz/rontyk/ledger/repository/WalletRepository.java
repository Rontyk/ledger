package kz.rontyk.ledger.repository;

import jakarta.persistence.LockModeType;
import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.entities.enums.SystemWalletCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, Long> {
    Optional<Wallet> findBySystemWalletCode(SystemWalletCode systemWalletCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.systemWalletCode = :code")
    Optional<Wallet> findBySystemWalletCodeForUpdate(@Param("code") SystemWalletCode code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.id = :id")
    Optional<Wallet> findByIdForUpdate(@Param("id") long id);
}
