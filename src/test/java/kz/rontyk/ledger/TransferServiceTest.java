package kz.rontyk.ledger;

import kz.rontyk.ledger.entities.Transfer;
import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.entities.enums.SystemWalletCode;
import kz.rontyk.ledger.entities.enums.TransferStatus;
import kz.rontyk.ledger.entities.enums.TransferType;
import kz.rontyk.ledger.exception.IdempotencyKeyConflictException;
import kz.rontyk.ledger.exception.InsufficientFundsException;
import kz.rontyk.ledger.exception.WalletNotFoundException;
import kz.rontyk.ledger.repository.TransferRepository;
import kz.rontyk.ledger.repository.WalletRepository;
import kz.rontyk.ledger.service.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TransferServiceTest {

    @Autowired
    TransferService transferService;

    @Autowired
    WalletRepository walletRepository;

    @Autowired
    TransferRepository transferRepository;

    @Test
    void topUpAddsMoneyToWallet() {
        Wallet wallet = newUserWallet();

        transferService.topUp(wallet.getId(), 1000);

        assertThat(balanceOf(wallet)).isEqualTo(1000);
    }

    @Test
    void topUpTakesMoneyFromExternal() {
        Wallet wallet = newUserWallet();
        long externalBefore = externalBalance();

        transferService.topUp(wallet.getId(), 1000);

        assertThat(externalBalance()).isEqualTo(externalBefore - 1000);
    }

    @Test
    void topUpSavesCompletedTransfer() {
        Wallet wallet = newUserWallet();
        long countBefore = transferRepository.count();

        transferService.topUp(wallet.getId(), 1000);

        assertThat(transferRepository.count()).isEqualTo(countBefore + 1);
        Transfer last = lastTransfer();
        assertThat(last.getTransferType()).isEqualTo(TransferType.TOPUP);
        assertThat(last.getTransferStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(last.getMoney()).isEqualTo(1000);
    }

    @Test
    void topUpToMissingWalletThrows() {
        assertThatThrownBy(() -> transferService.topUp(Long.MAX_VALUE, 1000))
                .isInstanceOf(WalletNotFoundException.class);
    }

    @Test
    void p2pMovesMoney() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();

        transferService.p2p(from.getId(), to.getId(), 300, UUID.randomUUID());

        assertThat(balanceOf(from)).isEqualTo(700);
        assertThat(balanceOf(to)).isEqualTo(300);
    }

    @Test
    void p2pSavesCompletedTransfer() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();
        long countBefore = transferRepository.count();

        transferService.p2p(from.getId(), to.getId(), 300, UUID.randomUUID());

        assertThat(transferRepository.count()).isEqualTo(countBefore + 1);
        Transfer last = lastTransfer();
        assertThat(last.getTransferType()).isEqualTo(TransferType.P2P);
        assertThat(last.getTransferStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(last.getMoney()).isEqualTo(300);
    }

    @Test
    void p2pWholeBalanceLeavesZero() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();

        transferService.p2p(from.getId(), to.getId(), 1000, UUID.randomUUID());

        assertThat(balanceOf(from)).isZero();
        assertThat(balanceOf(to)).isEqualTo(1000);
    }

    @Test
    void p2pMoreThanBalanceThrowsAndRollsBack() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();
        long countBefore = transferRepository.count();

        assertThatThrownBy(() -> transferService.p2p(from.getId(), to.getId(), 1001, UUID.randomUUID()))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(balanceOf(from)).isEqualTo(1000);
        assertThat(balanceOf(to)).isZero();
        assertThat(transferRepository.count()).isEqualTo(countBefore);
    }

    @Test
    void p2pToSelfThrows() {
        Wallet wallet = newUserWalletWith(1000);

        assertThatThrownBy(() -> transferService.p2p(wallet.getId(), wallet.getId(), 100, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(balanceOf(wallet)).isEqualTo(1000);
    }

    @Test
    void p2pZeroAmountThrows() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();

        assertThatThrownBy(() -> transferService.p2p(from.getId(), to.getId(), 0, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void p2pNegativeAmountThrows() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();

        assertThatThrownBy(() -> transferService.p2p(from.getId(), to.getId(), -100, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(balanceOf(from)).isEqualTo(1000);
        assertThat(balanceOf(to)).isZero();
    }

    @Test
    void p2pFromMissingWalletThrows() {
        Wallet to = newUserWallet();

        assertThatThrownBy(() -> transferService.p2p(Long.MAX_VALUE, to.getId(), 100, UUID.randomUUID()))
                .isInstanceOf(WalletNotFoundException.class);
    }

    @Test
    void p2pToMissingWalletThrowsAndRollsBack() {
        Wallet from = newUserWalletWith(1000);

        assertThatThrownBy(() -> transferService.p2p(from.getId(), Long.MAX_VALUE, 100, UUID.randomUUID()))
                .isInstanceOf(WalletNotFoundException.class);

        assertThat(balanceOf(from)).isEqualTo(1000);
    }

    @Test
    void sumOfAllWalletsIsAlwaysZero() {
        Wallet a = newUserWallet();
        Wallet b = newUserWallet();

        transferService.topUp(a.getId(), 5000);
        transferService.p2p(a.getId(), b.getId(), 1200, UUID.randomUUID());
        transferService.topUp(b.getId(), 300);
        assertThatThrownBy(() -> transferService.p2p(b.getId(), a.getId(), 999_999, UUID.randomUUID()))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(sumOfAllWallets()).isZero();
    }

    @Test
    void lostUpdateInTransfers() throws Exception {
        long transferCountBefore = transferRepository.count();
        Wallet a = newUserWalletWith(1000);
        Wallet b = newUserWallet();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < 10; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    transferService.p2p(a.getId(), b.getId(), 100, UUID.randomUUID());
                    return null;
                }));
            }

            start.countDown();

            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }

        Wallet actualA = walletRepository.findById(a.getId()).orElseThrow();
        Wallet actualB = walletRepository.findById(b.getId()).orElseThrow();

        assertThat(transferRepository.count()).isEqualTo(transferCountBefore + 11);
        assertThat(List.of(balanceOf(actualA), balanceOf(actualB))).containsExactly(0L, 1000L);
    }

    @Test
    void doubleSpending() throws Exception {
        Wallet a = newUserWalletWith(100);
        Wallet b = newUserWallet();

        long transferCountBefore = transferRepository.count();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < 10; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    transferService.p2p(a.getId(), b.getId(), 100, UUID.randomUUID());
                    return null;
                }));
            }

            start.countDown();

            int successes = 0;
            int insufficientFunds = 0;

            for (Future<?> future : futures) {
                try {
                    future.get();
                    successes++;
                } catch (ExecutionException e) {
                    if (e.getCause() instanceof InsufficientFundsException) {
                        insufficientFunds++;
                    } else {
                        throw e;
                    }
                }
            }

            assertThat(successes).isEqualTo(1);
            assertThat(insufficientFunds).isEqualTo(9);
        } finally {
            pool.shutdownNow();
        }

        Wallet actualA = walletRepository.findById(a.getId()).orElseThrow();
        Wallet actualB = walletRepository.findById(b.getId()).orElseThrow();

        assertThat(balanceOf(actualA)).isEqualTo(0L);
        assertThat(balanceOf(actualB)).isEqualTo(100L);
        assertThat(transferRepository.count()).isEqualTo(transferCountBefore + 1);
    }

    @Test
    void testForDeadLock() throws Exception {
        Wallet a = newUserWalletWith(1000);
        Wallet b = newUserWalletWith(1000);

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < 5; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    transferService.p2p(a.getId(), b.getId(), 100, UUID.randomUUID());
                    return null;
                }));

                futures.add(pool.submit(() -> {
                    start.await();
                    transferService.p2p(b.getId(), a.getId(), 100, UUID.randomUUID());
                    return null;
                }));
            }

            start.countDown();

            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        Wallet actualA = walletRepository.findById(a.getId()).orElseThrow();
        Wallet actualB = walletRepository.findById(b.getId()).orElseThrow();

        assertThat(balanceOf(actualA)).isEqualTo(1000L);
        assertThat(balanceOf(actualB)).isEqualTo(1000L);
    }

    @Test
    void sameIdempotencyKeyReturnsSameTransfer() {
        Wallet a = newUserWalletWith(1000);
        Wallet b = newUserWallet();

        long transferCountBefore = transferRepository.count();
        UUID key = UUID.randomUUID();

        Transfer first = transferService.p2p(
                a.getId(), b.getId(), 100, key
        );

        Transfer second = transferService.p2p(
                a.getId(), b.getId(), 100, key
        );

        assertThat(second.getId()).isEqualTo(first.getId());

        Wallet actualA = walletRepository.findById(a.getId()).orElseThrow();
        Wallet actualB = walletRepository.findById(b.getId()).orElseThrow();

        assertThat(balanceOf(actualA)).isEqualTo(900L);
        assertThat(balanceOf(actualB)).isEqualTo(100L);
        assertThat(transferRepository.count()).isEqualTo(transferCountBefore + 1);
    }

    @Test
    void differentIdempotencyKeysCreateDifferentTransfers() {
        Wallet a = newUserWalletWith(1000);
        Wallet b = newUserWallet();

        long transferCountBefore = transferRepository.count();

        Transfer first = transferService.p2p(
                a.getId(), b.getId(), 100, UUID.randomUUID()
        );

        Transfer second = transferService.p2p(
                a.getId(), b.getId(), 100, UUID.randomUUID()
        );

        assertThat(first.getId()).isNotEqualTo(second.getId());

        Wallet actualA = walletRepository.findById(a.getId()).orElseThrow();
        Wallet actualB = walletRepository.findById(b.getId()).orElseThrow();

        assertThat(balanceOf(actualA)).isEqualTo(800L);
        assertThat(balanceOf(actualB)).isEqualTo(200L);
        assertThat(transferRepository.count()).isEqualTo(transferCountBefore + 2);
    }

    @Test
    void concurrentRequestsWithSameIdempotencyKeyCreateOneTransfer()
            throws Exception {
        Wallet a = newUserWalletWith(1000);
        Wallet b = newUserWallet();

        long transferCountBefore = transferRepository.count();
        UUID key = UUID.randomUUID();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Transfer>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < 10; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return transferService.p2p(
                            a.getId(), b.getId(), 100, key
                    );
                }));
            }

            start.countDown();

            List<Transfer> results = new ArrayList<>();

            for (Future<Transfer> future : futures) {
                results.add(future.get());
            }

            long expectedId = results.getFirst().getId();

            assertThat(results)
                    .allSatisfy(transfer ->
                            assertThat(transfer.getId()).isEqualTo(expectedId));

        } finally {
            pool.shutdownNow();
        }

        Wallet actualA = walletRepository.findById(a.getId()).orElseThrow();
        Wallet actualB = walletRepository.findById(b.getId()).orElseThrow();

        assertThat(balanceOf(actualA)).isEqualTo(900L);
        assertThat(balanceOf(actualB)).isEqualTo(100L);
        assertThat(transferRepository.count()).isEqualTo(transferCountBefore + 1);
    }

    @Test
    void sameIdempotencyKeyWithDifferentAmountReturns422() {
        Wallet a = newUserWalletWith(1000);
        Wallet b = newUserWallet();

        long transferCountBefore = transferRepository.count();
        UUID key = UUID.randomUUID();

        Transfer first = transferService.p2p(
                a.getId(), b.getId(), 100, key
        );

        assertThatThrownBy(() -> transferService.p2p(
                a.getId(), b.getId(), 200, key
        )).isInstanceOf(IdempotencyKeyConflictException.class);

        Wallet actualA = walletRepository.findById(a.getId()).orElseThrow();
        Wallet actualB = walletRepository.findById(b.getId()).orElseThrow();

        assertThat(balanceOf(actualA)).isEqualTo(900L);
        assertThat(balanceOf(actualB)).isEqualTo(100L);
        assertThat(transferRepository.count()).isEqualTo(transferCountBefore + 1);
    }


    private Wallet newUserWallet() {
        return walletRepository.save(Wallet.forUser());
    }

    private Wallet newUserWalletWith(long money) {
        Wallet wallet = newUserWallet();
        transferService.topUp(wallet.getId(), money);
        return wallet;
    }

    private long balanceOf(Wallet wallet) {
        return walletRepository.findById(wallet.getId()).orElseThrow().getMoney();
    }

    private long externalBalance() {
        return walletRepository.findBySystemWalletCode(SystemWalletCode.EXTERNAL).orElseThrow().getMoney();
    }

    private long sumOfAllWallets() {
        return walletRepository.findAll().stream().mapToLong(Wallet::getMoney).sum();
    }

    private Transfer lastTransfer() {
        return transferRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).getFirst();
    }
}
