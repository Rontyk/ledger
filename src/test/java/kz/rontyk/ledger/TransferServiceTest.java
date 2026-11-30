package kz.rontyk.ledger;

import kz.rontyk.ledger.entities.Transfer;
import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.entities.enums.SystemWalletCode;
import kz.rontyk.ledger.entities.enums.TransferStatus;
import kz.rontyk.ledger.entities.enums.TransferType;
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

        transferService.p2p(from.getId(), to.getId(), 300);

        assertThat(balanceOf(from)).isEqualTo(700);
        assertThat(balanceOf(to)).isEqualTo(300);
    }

    @Test
    void p2pSavesCompletedTransfer() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();
        long countBefore = transferRepository.count();

        transferService.p2p(from.getId(), to.getId(), 300);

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

        transferService.p2p(from.getId(), to.getId(), 1000);

        assertThat(balanceOf(from)).isZero();
        assertThat(balanceOf(to)).isEqualTo(1000);
    }

    @Test
    void p2pMoreThanBalanceThrowsAndRollsBack() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();
        long countBefore = transferRepository.count();

        assertThatThrownBy(() -> transferService.p2p(from.getId(), to.getId(), 1001))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(balanceOf(from)).isEqualTo(1000);
        assertThat(balanceOf(to)).isZero();
        assertThat(transferRepository.count()).isEqualTo(countBefore);
    }

    @Test
    void p2pToSelfThrows() {
        Wallet wallet = newUserWalletWith(1000);

        assertThatThrownBy(() -> transferService.p2p(wallet.getId(), wallet.getId(), 100))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(balanceOf(wallet)).isEqualTo(1000);
    }

    @Test
    void p2pZeroAmountThrows() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();

        assertThatThrownBy(() -> transferService.p2p(from.getId(), to.getId(), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void p2pNegativeAmountThrows() {
        Wallet from = newUserWalletWith(1000);
        Wallet to = newUserWallet();

        assertThatThrownBy(() -> transferService.p2p(from.getId(), to.getId(), -100))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(balanceOf(from)).isEqualTo(1000);
        assertThat(balanceOf(to)).isZero();
    }

    @Test
    void p2pFromMissingWalletThrows() {
        Wallet to = newUserWallet();

        assertThatThrownBy(() -> transferService.p2p(Long.MAX_VALUE, to.getId(), 100))
                .isInstanceOf(WalletNotFoundException.class);
    }

    @Test
    void p2pToMissingWalletThrowsAndRollsBack() {
        Wallet from = newUserWalletWith(1000);

        assertThatThrownBy(() -> transferService.p2p(from.getId(), Long.MAX_VALUE, 100))
                .isInstanceOf(WalletNotFoundException.class);

        assertThat(balanceOf(from)).isEqualTo(1000);
    }

    @Test
    void sumOfAllWalletsIsAlwaysZero() {
        Wallet a = newUserWallet();
        Wallet b = newUserWallet();

        transferService.topUp(a.getId(), 5000);
        transferService.p2p(a.getId(), b.getId(), 1200);
        transferService.topUp(b.getId(), 300);
        assertThatThrownBy(() -> transferService.p2p(b.getId(), a.getId(), 999_999))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(sumOfAllWallets()).isZero();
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
