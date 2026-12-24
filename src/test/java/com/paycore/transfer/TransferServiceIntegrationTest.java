package com.paycore.transfer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class TransferServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17")
            .withDatabaseName("paycore")
            .withUsername("paycore")
            .withPassword("paycore-test-password");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired TransferService transfers;

    private UUID sender;
    private UUID recipient;
    private UUID sourceWallet;
    private UUID destinationWallet;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from audit_logs");
        jdbc.update("delete from ledger_entries");
        jdbc.update("delete from transfers");
        jdbc.update("delete from idempotency_records");
        jdbc.update("delete from wallets");
        jdbc.update("delete from refresh_tokens");
        jdbc.update("delete from app_users");

        sender = UUID.randomUUID();
        recipient = UUID.randomUUID();
        sourceWallet = UUID.randomUUID();
        destinationWallet = UUID.randomUUID();
        jdbc.update("insert into app_users(id,email,password_hash,role,status) values (?,?,?,'CUSTOMER','ACTIVE')",
                sender, "sender@example.test", "not-used-in-this-test");
        jdbc.update("insert into app_users(id,email,password_hash,role,status) values (?,?,?,'CUSTOMER','ACTIVE')",
                recipient, "recipient@example.test", "not-used-in-this-test");
        jdbc.update("insert into wallets(id,user_id,currency,available_balance,status) values (?,?, 'INR', 100.00, 'ACTIVE')",
                sourceWallet, sender);
        jdbc.update("insert into wallets(id,user_id,currency,available_balance,status) values (?,?, 'INR', 25.00, 'ACTIVE')",
                destinationWallet, recipient);
    }

    @Test
    void transferUpdatesBalancesAndCreatesBalancedLedger() {
        var result = transfers.create(sender, "test-key-1", request("50.00"));
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(balance(sourceWallet)).isEqualByComparingTo("50.00");
        assertThat(balance(destinationWallet)).isEqualByComparingTo("75.00");
        assertThat(jdbc.queryForObject("select count(*) from ledger_entries where transfer_id=?", Integer.class, UUID.fromString(result.id()))).isEqualTo(2);
        assertThat(jdbc.queryForObject("select sum(case when entry_type='DEBIT' then amount else 0 end)-sum(case when entry_type='CREDIT' then amount else 0 end) from ledger_entries where transfer_id=?", BigDecimal.class, UUID.fromString(result.id()))).isEqualByComparingTo("0.0000");
    }

    @Test
    void sameIdempotencyKeyReplaysOriginalTransferWithoutSecondDebit() {
        var first = transfers.create(sender, "same-key", request("10.00"));
        var replay = transfers.create(sender, "same-key", request("10.00"));
        assertThat(replay.id()).isEqualTo(first.id());
        assertThat(balance(sourceWallet)).isEqualByComparingTo("90.00");
        assertThat(jdbc.queryForObject("select count(*) from transfers", Integer.class)).isEqualTo(1);
    }

    @Test
    void insufficientFundsLeavesBothWalletsAndLedgerUnchanged() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transfers.create(sender, "too-large", request("1000.00")))
                .isInstanceOf(RuntimeException.class);
        assertThat(balance(sourceWallet)).isEqualByComparingTo("100.00");
        assertThat(balance(destinationWallet)).isEqualByComparingTo("25.00");
        assertThat(jdbc.queryForObject("select count(*) from transfers", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from ledger_entries", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from idempotency_records", Integer.class)).isZero();
    }

    @Test
    void expiredIdempotencyKeyCanBeReusedForANewTransfer() {
        var first = transfers.create(sender, "expired-key", request("5.00"));
        jdbc.update("update idempotency_records set expires_at=current_timestamp - interval '1 second' where owner_user_id=? and idempotency_key=?", sender, "expired-key");

        var second = transfers.create(sender, "expired-key", request("6.00"));

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(balance(sourceWallet)).isEqualByComparingTo("89.00");
        assertThat(jdbc.queryForObject("select count(*) from transfers", Integer.class)).isEqualTo(2);
    }

    @Test
    void reusingKeyForDifferentPayloadIsRejected() {
        transfers.create(sender, "payload-key", request("5.00"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transfers.create(sender, "payload-key", request("6.00")))
                .hasMessageContaining("different request");
        assertThat(balance(sourceWallet)).isEqualByComparingTo("95.00");
        assertThat(jdbc.queryForObject("select count(*) from transfers", Integer.class)).isEqualTo(1);
    }

    @Test
    void userCannotTransferFromAnotherUsersWallet() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transfers.create(recipient, "not-owner", request("1.00")))
                .hasMessageContaining("do not own");
        assertThat(balance(sourceWallet)).isEqualByComparingTo("100.00");
        assertThat(jdbc.queryForObject("select count(*) from transfers", Integer.class)).isZero();
    }

    @Test
    void concurrentTransfersCannotOverdrawSourceWallet() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> one = pool.submit(() -> attemptAfter(start, "concurrent-1"));
            Future<Boolean> two = pool.submit(() -> attemptAfter(start, "concurrent-2"));
            start.countDown();
            int successes = (one.get() ? 1 : 0) + (two.get() ? 1 : 0);
            assertThat(successes).isEqualTo(1);
            assertThat(balance(sourceWallet)).isEqualByComparingTo("20.00");
            assertThat(jdbc.queryForObject("select count(*) from transfers", Integer.class)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private boolean attemptAfter(CountDownLatch start, String key) throws Exception {
        start.await();
        try { transfers.create(sender, key, request("80.00")); return true; }
        catch (RuntimeException expectedForLosingConcurrentRequest) { return false; }
    }

    private TransferDtos.CreateTransferRequest request(String amount) {
        return new TransferDtos.CreateTransferRequest(sourceWallet, destinationWallet, new BigDecimal(amount), "integration-test");
    }

    private BigDecimal balance(UUID walletId) {
        return jdbc.queryForObject("select available_balance from wallets where id=?", BigDecimal.class, walletId);
    }
}
