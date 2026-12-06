package kz.rontyk.ledger;

import kz.rontyk.ledger.entities.User;
import kz.rontyk.ledger.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Keycloak не нужен: jwt() подкладывает готовый токен в обход проверки подписи.
// База общая на все тесты, поэтому у каждого свой sub и свой телефон.
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MeControllerTest {

    private static final AtomicInteger PHONE_COUNTER = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    // ---------- без токена ----------

    @Test
    void getWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void postWithoutTokenReturns401AndCreatesNothing() throws Exception {
        long countBefore = userRepository.count();

        mockMvc.perform(post("/api/me")).andExpect(status().isUnauthorized());

        assertThat(userRepository.count()).isEqualTo(countBefore);
    }

    // ---------- POST /api/me ----------

    @Test
    void firstPostCreatesUserFromToken() throws Exception {
        UUID sub = UUID.randomUUID();
        String phone = newPhone();

        mockMvc.perform(post("/api/me").with(token(sub, phone)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.keycloakId").value(sub.toString()))
                .andExpect(jsonPath("$.phone").value(phone))
                .andExpect(jsonPath("$.hasWallet").value(false));

        User user = userRepository.findByKeycloakId(sub).orElseThrow();
        assertThat(user.getName()).isEqualTo("Test");
        assertThat(user.getSurname()).isEqualTo("User");
        assertThat(user.getPhone()).isEqualTo(phone);
        assertThat(user.getWallet()).isNull();
    }

    @Test
    void secondPostReturns200AndDoesNotDuplicate() throws Exception {
        UUID sub = UUID.randomUUID();
        String phone = newPhone();
        mockMvc.perform(post("/api/me").with(token(sub, phone)))
                .andExpect(status().isCreated());
        long countAfterFirst = userRepository.count();

        mockMvc.perform(post("/api/me").with(token(sub, phone)))
                .andExpect(status().isOk());

        assertThat(userRepository.count()).isEqualTo(countAfterFirst);
    }

    @Test
    void postWithTakenPhoneReturns409() throws Exception {
        String phone = newPhone();
        mockMvc.perform(post("/api/me").with(token(UUID.randomUUID(), phone)))
                .andExpect(status().isCreated());
        UUID secondSub = UUID.randomUUID();

        mockMvc.perform(post("/api/me").with(token(secondSub, phone)))
                .andExpect(status().isConflict());

        assertThat(userRepository.findByKeycloakId(secondSub)).isEmpty();
    }

    @Test
    void postWithInvalidPhoneFormatReturns400AndCreatesNothing() throws Exception {
        UUID sub = UUID.randomUUID();

        mockMvc.perform(post("/api/me").with(token(sub, "87011234567")))
                .andExpect(status().isBadRequest());

        assertThat(userRepository.findByKeycloakId(sub)).isEmpty();
    }

    // ---------- смена телефона в Keycloak ----------

    @Test
    void postWithNewPhoneUpdatesIt() throws Exception {
        UUID sub = UUID.randomUUID();
        mockMvc.perform(post("/api/me").with(token(sub, newPhone())))
                .andExpect(status().isCreated());
        String newPhone = newPhone();

        mockMvc.perform(post("/api/me").with(token(sub, newPhone)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value(newPhone));

        assertThat(userRepository.findByKeycloakId(sub).orElseThrow().getPhone()).isEqualTo(newPhone);
    }

    @Test
    void postWithNewPhoneTakenByAnotherUserReturns409AndKeepsOldPhone() throws Exception {
        String takenPhone = newPhone();
        mockMvc.perform(post("/api/me").with(token(UUID.randomUUID(), takenPhone)))
                .andExpect(status().isCreated());
        UUID sub = UUID.randomUUID();
        String oldPhone = newPhone();
        mockMvc.perform(post("/api/me").with(token(sub, oldPhone)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/me").with(token(sub, takenPhone)))
                .andExpect(status().isConflict());

        assertThat(userRepository.findByKeycloakId(sub).orElseThrow().getPhone()).isEqualTo(oldPhone);
    }

    @Test
    void postWithNewPhoneInInvalidFormatReturns400AndKeepsOldPhone() throws Exception {
        UUID sub = UUID.randomUUID();
        String oldPhone = newPhone();
        mockMvc.perform(post("/api/me").with(token(sub, oldPhone)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/me").with(token(sub, "+7 701 123 45 67")))
                .andExpect(status().isBadRequest());

        assertThat(userRepository.findByKeycloakId(sub).orElseThrow().getPhone()).isEqualTo(oldPhone);
    }

    // ---------- GET /api/me ----------

    @Test
    void getBeforeActivationReturns404AndCreatesNothing() throws Exception {
        UUID sub = UUID.randomUUID();

        mockMvc.perform(get("/api/me").with(token(sub, newPhone())))
                .andExpect(status().isNotFound());

        assertThat(userRepository.findByKeycloakId(sub)).isEmpty();
    }

    @Test
    void getAfterActivationReturns200() throws Exception {
        UUID sub = UUID.randomUUID();
        String phone = newPhone();
        mockMvc.perform(post("/api/me").with(token(sub, phone)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/me").with(token(sub, phone)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keycloakId").value(sub.toString()))
                .andExpect(jsonPath("$.phone").value(phone))
                .andExpect(jsonPath("$.hasWallet").value(false));
    }

    @Test
    void errorIsProblemDetailWithoutStackTrace() throws Exception {
        mockMvc.perform(get("/api/me").with(token(UUID.randomUUID(), newPhone())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.stack_trace").doesNotExist())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    // ---------- плохой токен ----------

    @Test
    void postWithoutPhoneClaimReturns400AndCreatesNothing() throws Exception {
        UUID sub = UUID.randomUUID();

        mockMvc.perform(post("/api/me").with(jwt().jwt(j -> j
                        .subject(sub.toString())
                        .claim("given_name", "Test")
                        .claim("family_name", "User"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Claim 'phone' is missing in the token"));

        assertThat(userRepository.findByKeycloakId(sub)).isEmpty();
    }

    // ---------- помощники ----------

    private static RequestPostProcessor token(UUID sub, String phone) {
        return jwt().jwt(j -> j
                .subject(sub.toString())
                .claim("given_name", "Test")
                .claim("family_name", "User")
                .claim("phone", phone));
    }

    private static String newPhone() {
        return "+7701%07d".formatted(PHONE_COUNTER.incrementAndGet());
    }
}
