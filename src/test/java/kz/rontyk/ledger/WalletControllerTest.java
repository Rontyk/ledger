package kz.rontyk.ledger;

import kz.rontyk.ledger.entities.User;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class WalletControllerTest {

    private static final AtomicInteger PHONE_COUNTER = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    WalletRepository walletRepository;

    @Test
    void requestsWithoutTokenReturn401() throws Exception {
        mockMvc.perform(get("/api/me/wallet")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/wallet")).andExpect(status().isUnauthorized());
        mockMvc.perform(topUpRequest(100)).andExpect(status().isUnauthorized());
    }

    @Test
    void openCreatesEmptyWallet() throws Exception {
        RequestPostProcessor token = activatedUser();

        mockMvc.perform(post("/api/me/wallet").with(token))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/me/wallet"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.currency").value("KZT"));
    }

    @Test
    void openBeforeActivationReturns404() throws Exception {
        mockMvc.perform(post("/api/me/wallet").with(token(UUID.randomUUID(), newPhone())))
                .andExpect(status().isNotFound());
    }

    @Test
    void secondOpenReturns409AndKeepsFirstWallet() throws Exception {
        UUID sub = UUID.randomUUID();
        RequestPostProcessor token = activatedUser(sub);
        mockMvc.perform(post("/api/me/wallet").with(token)).andExpect(status().isCreated());
        long firstWalletId = walletIdOf(sub);
        long walletsAfterFirst = walletRepository.count();

        mockMvc.perform(post("/api/me/wallet").with(token))
                .andExpect(status().isConflict());

        assertThat(walletIdOf(sub)).isEqualTo(firstWalletId);
        assertThat(walletRepository.count()).isEqualTo(walletsAfterFirst);
    }

    @Test
    void getReturnsWallet() throws Exception {
        UUID sub = UUID.randomUUID();
        RequestPostProcessor token = userWithWallet(sub);

        mockMvc.perform(get("/api/me/wallet").with(token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(walletIdOf(sub)))
                .andExpect(jsonPath("$.balance").value(0));
    }

    @Test
    void getWithoutWalletReturns404() throws Exception {
        mockMvc.perform(get("/api/me/wallet").with(activatedUser()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getBeforeActivationReturns404() throws Exception {
        mockMvc.perform(get("/api/me/wallet").with(token(UUID.randomUUID(), newPhone())))
                .andExpect(status().isNotFound());
    }

    @Test
    void topUpAddsMoneyAndReturnsNewBalance() throws Exception {
        UUID sub = UUID.randomUUID();
        RequestPostProcessor token = userWithWallet(sub);

        mockMvc.perform(topUpRequest(50_000).with(token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(50_000));
        mockMvc.perform(topUpRequest(1_500).with(token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(51_500));

        assertThat(balanceOf(sub)).isEqualTo(51_500);
    }

    @Test
    void topUpWithZeroOrNegativeAmountReturns400() throws Exception {
        UUID sub = UUID.randomUUID();
        RequestPostProcessor token = userWithWallet(sub);

        mockMvc.perform(topUpRequest(0).with(token)).andExpect(status().isBadRequest());
        mockMvc.perform(topUpRequest(-100).with(token)).andExpect(status().isBadRequest());

        assertThat(balanceOf(sub)).isZero();
    }

    @Test
    void topUpWithoutAmountReturns400() throws Exception {
        UUID sub = UUID.randomUUID();
        RequestPostProcessor token = userWithWallet(sub);

        mockMvc.perform(post("/api/me/wallet/top-up").with(token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        assertThat(balanceOf(sub)).isZero();
    }

    @Test
    void topUpWithoutWalletReturns404() throws Exception {
        mockMvc.perform(topUpRequest(100).with(activatedUser()))
                .andExpect(status().isNotFound());
    }

    private RequestPostProcessor activatedUser() throws Exception {
        return activatedUser(UUID.randomUUID());
    }

    private RequestPostProcessor activatedUser(UUID sub) throws Exception {
        RequestPostProcessor token = token(sub, newPhone());
        mockMvc.perform(post("/api/me").with(token)).andExpect(status().isCreated());
        return token;
    }

    private RequestPostProcessor userWithWallet(UUID sub) throws Exception {
        RequestPostProcessor token = activatedUser(sub);
        mockMvc.perform(post("/api/me/wallet").with(token)).andExpect(status().isCreated());
        return token;
    }

    private static MockHttpServletRequestBuilder topUpRequest(long amount) {
        return post("/api/me/wallet/top-up")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": %d}".formatted(amount));
    }

    private long walletIdOf(UUID sub) {
        User user = userRepository.findByKeycloakId(sub).orElseThrow();
        return user.getWallet().getId();
    }

    private long balanceOf(UUID sub) {
        return walletRepository.findById(walletIdOf(sub)).orElseThrow().getMoney();
    }

    private static RequestPostProcessor token(UUID sub, String phone) {
        return jwt().jwt(j -> j
                .subject(sub.toString())
                .claim("given_name", "Test")
                .claim("family_name", "User")
                .claim("phone", phone));
    }

    private static String newPhone() {
        return "+7702%07d".formatted(PHONE_COUNTER.incrementAndGet());
    }
}
