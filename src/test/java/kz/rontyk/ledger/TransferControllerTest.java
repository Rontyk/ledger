package kz.rontyk.ledger;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import kz.rontyk.ledger.constants.MoneyLimits;
import kz.rontyk.ledger.entities.Wallet;
import kz.rontyk.ledger.repository.TransferRepository;
import kz.rontyk.ledger.repository.UserRepository;
import kz.rontyk.ledger.repository.WalletRepository;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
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

    @Autowired
    EntityManagerFactory entityManagerFactory;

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

    @Test
    void historyShowsOnlyOwnTransfersForBothSides() throws Exception {
        Client a = clientWithWallet("Test", "User");
        Client b = clientWithWallet("Alice", "Brown");
        topUp(a, 5_000);
        topUp(a, 5_000);
        topUp(a, 5_000);

        mockMvc.perform(p2pRequest(b.phone(), 1_100).with(a.token())).andExpect(status().isCreated());

        mockMvc.perform(get("/api/transfers/history").with(a.token()))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(4)))
                .andExpect(jsonPath("$.content[0].transferType").value("P2P"))
                .andExpect(jsonPath("$.content[0].amount").value("-1100"))
                .andExpect(jsonPath("$.content[0].toUserName").value("Alice B."))
                .andExpect(jsonPath("$.content[1].transferType").value("TOPUP"))
                .andExpect(jsonPath("$.content[1].amount").value("+5000"))
                .andExpect(jsonPath("$.content[1].fromUserName").value("Transfer from other bank"));

        mockMvc.perform(get("/api/transfers/history").with(b.token()))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].transferType").value("P2P"))
                .andExpect(jsonPath("$.content[0].amount").value("+1100"))
                .andExpect(jsonPath("$.content[0].fromUserName").value("Test U."))
                .andExpect(jsonPath("$.page.totalElements").value(1));

    }

    @Test
    void historyLimitsPageSize() throws Exception {
        Client a = clientWithWallet("Test", "User");
        topUp(a, 1_000);
        topUp(a, 2_000);
        topUp(a, 3_000);

        mockMvc.perform(get("/api/transfers/history")
                        .param("page", "0")
                        .param("size", "2000")
                        .with(a.token()))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(100));
    }

    @Test
    void historyPagination() throws Exception {
        Client a = clientWithWallet("Test", "User");
        topUp(a, 1_000);
        topUp(a, 2_000);
        topUp(a, 3_000);

        mockMvc.perform(get("/api/transfers/history")
                        .param("page", "0")
                        .param("size", "2")
                        .with(a.token()))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].amount").value("+3000"))
                .andExpect(jsonPath("$.content[1].amount").value("+2000"))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));

        mockMvc.perform(get("/api/transfers/history")
                        .param("page", "1")
                        .param("size", "2")
                        .with(a.token()))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].amount").value("+1000"))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));
    }

    @Test
    void historyReturns404WhenUserHasNoWallet() throws Exception {
        Client client = activatedClient("Test", "User");

        mockMvc.perform(get("/api/transfers/history")
                        .with(client.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("You have no wallet, call POST /api/me/wallet"));
    }

    @Test
    void historyReturns404WhenProfileIsNotActivated() throws Exception {
        UUID sub = UUID.randomUUID();

        mockMvc.perform(get("/api/transfers/history")
                        .with(token(sub, newPhone(), "Test", "User")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail")
                        .value("Profile is not activated, call POST /api/me first"));

        assertThat(userRepository.findByKeycloakId(sub)).isEmpty();
    }

    @Test
    void historyUsesSameNumberOfQueriesForDifferentNumberOfSenders() throws Exception {
        Statistics stats = entityManagerFactory
                .unwrap(SessionFactory.class)
                .getStatistics();

        Client recipient3 = clientWithWallet("Recipient", "Three");
        Client recipient10 = clientWithWallet("Recipient", "Ten");

        for (int i = 0; i < 3; i++) {
            Client sender = clientWithWallet("Sender" + i, "Three");
            topUp(sender, 5_000);

            mockMvc.perform(p2pRequest(recipient3.phone(), 100).with(sender.token()))
                    .andExpect(status().isCreated());
        }

        for (int i = 0; i < 10; i++) {
            Client sender = clientWithWallet("Sender" + i, "Ten");
            topUp(sender, 5_000);

            mockMvc.perform(p2pRequest(recipient10.phone(), 100).with(sender.token()))
                    .andExpect(status().isCreated());
        }

        stats.clear();

        mockMvc.perform(get("/api/transfers/history").with(recipient3.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)));

        long queriesFor3 = stats.getPrepareStatementCount();

        stats.clear();

        mockMvc.perform(get("/api/transfers/history").with(recipient10.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(10)));

        long queriesFor10 = stats.getPrepareStatementCount();

        assertThat(queriesFor3).isPositive();

        assertThat(queriesFor3)
                .as("SQL statements for 3 different senders")
                .isEqualTo(queriesFor10);
    }

    @Test
    void p2pReturns400WhenIdempotencyKeyIsMissing() throws Exception {
        Client sender = clientWithWallet("Sender", "Test");
        Client recipient = clientWithWallet("Recipient", "Test");
        topUp(sender, 1_000);

        mockMvc.perform(post("/api/transfers/p2p")
                        .with(sender.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toPhone\": \"%s\", \"amount\": 100}"
                                .formatted(recipient.phone())))
                .andExpect(status().isBadRequest());

        assertThat(balanceOf(sender)).isEqualTo(1_000L);
        assertThat(balanceOf(recipient)).isZero();
    }

    @Test
    void repeatedP2pWithSameIdempotencyKeyMovesMoneyOnce() throws Exception {
        Client sender = clientWithWallet("Sender", "Test");
        Client recipient = clientWithWallet("Recipient", "Test");
        topUp(sender, 1_000);
        long transfersBefore = transferRepository.count();
        UUID key = UUID.randomUUID();

        String firstReceipt = mockMvc.perform(p2pRequest(recipient.phone(), 100, key).with(sender.token()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number firstId = JsonPath.read(firstReceipt, "$.id");

        mockMvc.perform(p2pRequest(recipient.phone(), 100, key).with(sender.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.amount").value(100));

        assertThat(balanceOf(sender)).isEqualTo(900);
        assertThat(balanceOf(recipient)).isEqualTo(100);
        assertThat(transferRepository.count()).isEqualTo(transfersBefore + 1);
    }

    @Test
    void sameIdempotencyKeyWithDifferentAmountReturns422() throws Exception {
        Client sender = clientWithWallet("Sender", "Test");
        Client recipient = clientWithWallet("Recipient", "Test");
        topUp(sender, 1_000);
        long transfersBefore = transferRepository.count();
        UUID key = UUID.randomUUID();

        mockMvc.perform(p2pRequest(recipient.phone(), 100, key).with(sender.token()))
                .andExpect(status().isCreated());

        mockMvc.perform(p2pRequest(recipient.phone(), 200, key).with(sender.token()))
                .andExpect(status().is(422));

        assertThat(balanceOf(sender)).isEqualTo(900);
        assertThat(balanceOf(recipient)).isEqualTo(100);
        assertThat(transferRepository.count()).isEqualTo(transfersBefore + 1);
    }

    @Test
    void p2pLimitChecking() throws Exception{
        Client a = clientWithWallet("Tom", "T");
        Client b = clientWithWallet("Bob", "B");
        topUp(a, MoneyLimits.MAX_FOR_ONE_OPERATION);
        topUp(a, 500_000);
        mockMvc.perform(post("/api/me/wallet/top-up").with(b.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": %d}".formatted(MoneyLimits.MAX_FOR_ONE_OPERATION + 1)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(p2pRequest(b.phone, MoneyLimits.MAX_FOR_ONE_OPERATION + 1).with(a.token)).andExpect(status().isBadRequest());
        mockMvc.perform(p2pRequest(b.phone, MoneyLimits.MAX_FOR_ONE_OPERATION).with(a.token)).andExpect(status().isCreated());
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
        return p2pRequest(toPhone, amount, UUID.randomUUID());
    }

    private static MockHttpServletRequestBuilder p2pRequest(String toPhone, long amount, UUID idempotencyKey) {
        return post("/api/transfers/p2p")
                .header("Idempotency-Key", idempotencyKey.toString())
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
