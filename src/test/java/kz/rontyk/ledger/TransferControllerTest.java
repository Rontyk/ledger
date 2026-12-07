package kz.rontyk.ledger;

import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.repository.TransferRepository;
import kz.rontyk.ledger.repository.UserRepository;
import kz.rontyk.ledger.repository.WalletRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class TransferControllerTest {

    private static final AtomicInteger PHONE_COUNTER = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    WalletRepository walletRepository;

    @Autowired
    TransferRepository transferRepository;

    @Test
    void p2pWithoutTokenReturns401() throws Exception {
        long transfersBefore = transferRepository.count();

        mockMvc.perform(p2pRequest(newPhone(), 100)).andExpect(status().isUnauthorized());

        assertThat(transferRepository.count()).isEqualTo(transfersBefore);
    }

    @Test
    void p2pMovesMoneyAndReturnsReceipt() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        Client recipient = clientWithWallet("Alice", "Brown");
        topUp(sender, 10_000);

        mockMvc.perform(p2pRequest(recipient.phone(), 2_500).with(sender.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.amount").value(2_500))
                .andExpect(jsonPath("$.currency").value("KZT"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.shortName").value("Alice B."));

        assertThat(balanceOf(sender)).isEqualTo(7_500);
        assertThat(balanceOf(recipient)).isEqualTo(2_500);
    }

    @Test
    void p2pDoesNotExposeRecipientDetails() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        Client recipient = clientWithWallet("Alice", "Brown");
        topUp(sender, 1_000);

        mockMvc.perform(p2pRequest(recipient.phone(), 100).with(sender.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.toWalletId").doesNotExist())
                .andExpect(jsonPath("$.toWallet").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist());
    }

    @Test
    void p2pWithInsufficientFundsReturns422AndMovesNothing() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        Client recipient = clientWithWallet("Alice", "Brown");
        topUp(sender, 1_000);
        long transfersBefore = transferRepository.count();

        mockMvc.perform(p2pRequest(recipient.phone(), 1_001).with(sender.token()))
                .andExpect(status().is(422));

        assertThat(balanceOf(sender)).isEqualTo(1_000);
        assertThat(balanceOf(recipient)).isZero();
        assertThat(transferRepository.count()).isEqualTo(transfersBefore);
    }

    @Test
    void p2pWholeBalanceLeavesZero() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        Client recipient = clientWithWallet("Alice", "Brown");
        topUp(sender, 1_000);

        mockMvc.perform(p2pRequest(recipient.phone(), 1_000).with(sender.token()))
                .andExpect(status().isCreated());

        assertThat(balanceOf(sender)).isZero();
        assertThat(balanceOf(recipient)).isEqualTo(1_000);
    }

    @Test
    void p2pToYourselfReturns400AndMovesNothing() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        topUp(sender, 1_000);

        mockMvc.perform(p2pRequest(sender.phone(), 100).with(sender.token()))
                .andExpect(status().isBadRequest());

        assertThat(balanceOf(sender)).isEqualTo(1_000);
    }

    @Test
    void p2pToUnknownPhoneReturns404() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        topUp(sender, 1_000);

        mockMvc.perform(p2pRequest(newPhone(), 100).with(sender.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Recipient not found"));

        assertThat(balanceOf(sender)).isEqualTo(1_000);
    }

    @Test
    void p2pToUserWithoutWalletReturns404() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        Client recipient = activatedClient("Alice", "Brown");
        topUp(sender, 1_000);

        mockMvc.perform(p2pRequest(recipient.phone(), 100).with(sender.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Recipient has no wallet"));

        assertThat(balanceOf(sender)).isEqualTo(1_000);
    }

    @Test
    void p2pWithoutOwnWalletReturns404() throws Exception {
        Client sender = activatedClient("Test", "User");
        Client recipient = clientWithWallet("Alice", "Brown");

        mockMvc.perform(p2pRequest(recipient.phone(), 100).with(sender.token()))
                .andExpect(status().isNotFound());

        assertThat(balanceOf(recipient)).isZero();
    }

    @Test
    void p2pBeforeActivationReturns404() throws Exception {
        Client recipient = clientWithWallet("Alice", "Brown");
        RequestPostProcessor notActivated = token(UUID.randomUUID(), newPhone(), "Test", "User");

        mockMvc.perform(p2pRequest(recipient.phone(), 100).with(notActivated))
                .andExpect(status().isNotFound());
    }

    @Test
    void p2pWithZeroOrNegativeAmountReturns400() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        Client recipient = clientWithWallet("Alice", "Brown");
        topUp(sender, 1_000);

        mockMvc.perform(p2pRequest(recipient.phone(), 0).with(sender.token()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(p2pRequest(recipient.phone(), -100).with(sender.token()))
                .andExpect(status().isBadRequest());

        assertThat(balanceOf(sender)).isEqualTo(1_000);
        assertThat(balanceOf(recipient)).isZero();
    }

    @Test
    void p2pWithBlankPhoneReturns400() throws Exception {
        Client sender = clientWithWallet("Test", "User");
        topUp(sender, 1_000);

        mockMvc.perform(p2pRequest("  ", 100).with(sender.token()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/transfers/p2p").with(sender.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 100}"))
                .andExpect(status().isBadRequest());

        assertThat(balanceOf(sender)).isEqualTo(1_000);
    }

    @Test
    void sumOfAllWalletsStaysZero() throws Exception {
        Client a = clientWithWallet("Test", "User");
        Client b = clientWithWallet("Alice", "Brown");

        topUp(a, 5_000);
        mockMvc.perform(p2pRequest(b.phone(), 1_200).with(a.token())).andExpect(status().isCreated());
        mockMvc.perform(p2pRequest(a.phone(), 200).with(b.token())).andExpect(status().isCreated());
        mockMvc.perform(p2pRequest(b.phone(), 999_999).with(a.token())).andExpect(status().is(422));

        assertThat(balanceOf(a)).isEqualTo(4_000);
        assertThat(balanceOf(b)).isEqualTo(1_000);
        assertThat(walletRepository.findAll().stream().mapToLong(Wallet::getMoney).sum()).isZero();
    }

    private record Client(UUID sub, String phone, RequestPostProcessor token) {
    }

    private Client activatedClient(String name, String surname) throws Exception {
        UUID sub = UUID.randomUUID();
        String phone = newPhone();
        RequestPostProcessor token = token(sub, phone, name, surname);
        mockMvc.perform(post("/api/me").with(token)).andExpect(status().isCreated());
        return new Client(sub, phone, token);
    }

    private Client clientWithWallet(String name, String surname) throws Exception {
        Client client = activatedClient(name, surname);
        mockMvc.perform(post("/api/me/wallet").with(client.token())).andExpect(status().isCreated());
        return client;
    }

    private void topUp(Client client, long amount) throws Exception {
        mockMvc.perform(post("/api/me/wallet/top-up").with(client.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": %d}".formatted(amount)))
                .andExpect(status().isOk());
    }

    private long balanceOf(Client client) {
        long walletId = userRepository.findByKeycloakId(client.sub()).orElseThrow().getWallet().getId();
        return walletRepository.findById(walletId).orElseThrow().getMoney();
    }

    private static MockHttpServletRequestBuilder p2pRequest(String toPhone, long amount) {
        return post("/api/transfers/p2p")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"toPhone\": \"%s\", \"amount\": %d}".formatted(toPhone, amount));
    }

    private static RequestPostProcessor token(UUID sub, String phone, String name, String surname) {
        return jwt().jwt(j -> j
                .subject(sub.toString())
                .claim("given_name", name)
                .claim("family_name", surname)
                .claim("phone", phone));
    }

    private static String newPhone() {
        return "+7703%07d".formatted(PHONE_COUNTER.incrementAndGet());
    }
}
