package kz.rontyk.ledger;


import kz.rontyk.ledger.entities.User;
import kz.rontyk.ledger.exception.WalletAlreadyExistException;
import kz.rontyk.ledger.repository.UserRepository;
import kz.rontyk.ledger.repository.WalletRepository;
import kz.rontyk.ledger.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
public class WalletServiceTest {

    private static final AtomicInteger PHONE_COUNTER = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    WalletRepository walletRepository;

    @Autowired
    WalletService walletService;

    @Test
    void checkingForWalletDoubleOpening() throws Exception {
        Client a = activatedClient("Tom", "T");

        long walletCountBefore = walletRepository.count();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < 10; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    walletService.open(a.sub());
                    return null;
                }));
            }

            start.countDown();

            int successes = 0;
            int failures = 0;

            for (Future<?> future : futures) {
                try {
                    future.get();
                    successes++;
                    }catch (ExecutionException e) {
                    Throwable cause = e.getCause();

                    if (cause instanceof ObjectOptimisticLockingFailureException
                            || cause instanceof WalletAlreadyExistException) {
                        failures++;
                    } else {
                        throw e;
                    }
                }
            }

            assertThat(successes).isEqualTo(1);
            assertThat(failures).isEqualTo(9);
            assertThat(walletRepository.count() - walletCountBefore).isEqualTo(1);

        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void openingWalletAndUpdatingOldUserShouldThrowOptimisticLockingException() throws Exception {
        Client a = activatedClient("Tom", "T");

        User user = userRepository.findByKeycloakId(a.sub())
                .orElseThrow();

        walletService.open(a.sub());

        assertThatThrownBy(() -> userRepository.saveAndFlush(user))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        User userFromDb = userRepository.findByKeycloakId(a.sub())
                .orElseThrow();

        assertThat(userFromDb.getWallet()).isNotNull();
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
        return "+7705%07d".formatted(PHONE_COUNTER.incrementAndGet());
    }
}
