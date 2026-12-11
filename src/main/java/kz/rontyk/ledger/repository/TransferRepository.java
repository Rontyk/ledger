package kz.rontyk.ledger.repository;

import kz.rontyk.ledger.entities.Transfer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TransferRepository extends JpaRepository<Transfer, Long> {

    @Query("""
        SELECT t FROM Transfer t
        WHERE t.fromWallet.id = :walletId
           OR t.toWallet.id = :walletId
        """)
    Page<Transfer> findHistory(
            @Param("walletId") long walletId,
            Pageable pageable
    );

}
