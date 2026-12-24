package com.paycore.transfer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paycore.common.ApiException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

@Service
public class TransferService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public TransferService(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    @Transactional
    public TransferDtos.TransferResponse create(UUID ownerId, String idempotencyKey, TransferDtos.CreateTransferRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128)
            throw ApiException.badRequest("IDEMPOTENCY_KEY_REQUIRED", "A valid Idempotency-Key header is required");
        if (request.sourceWalletId().equals(request.destinationWalletId()))
            throw ApiException.badRequest("SAME_WALLET", "Source and destination wallets must be different");
        if (request.amount().signum() <= 0 || request.amount().scale() > 4)
            throw ApiException.badRequest("INVALID_AMOUNT", "Amount must be positive and have at most four decimal places");

        String requestHash = hash(request.sourceWalletId() + "|" + request.destinationWalletId() + "|" + request.amount().stripTrailingZeros().toPlainString() + "|" + Objects.toString(request.reference(), ""));
        // Expired keys may be reused. Delete only the matching expired reservation;
        // the unique constraint and row lock below still serialize concurrent retries.
        jdbc.update("delete from idempotency_records where owner_user_id=? and idempotency_key=? and expires_at <= current_timestamp",
                ownerId, idempotencyKey);
        UUID reservationId = UUID.randomUUID();
        int inserted = jdbc.update("insert into idempotency_records(id,owner_user_id,idempotency_key,request_hash,state,expires_at) values (?,?,?,?, 'IN_PROGRESS', ?) on conflict (owner_user_id,idempotency_key) do nothing",
                reservationId, ownerId, idempotencyKey, requestHash, Instant.now().plusSeconds(86400));
        if (inserted == 0) {
            var records = jdbc.query("select request_hash,state,response_body::text as response_body from idempotency_records where owner_user_id=? and idempotency_key=? for update",
                    (rs,n) -> new IdempotencyRow(rs.getString("request_hash"), rs.getString("state"), rs.getString("response_body")), ownerId, idempotencyKey);
            if (records.isEmpty()) throw ApiException.conflict("IDEMPOTENCY_RETRY", "Please retry the request");
            IdempotencyRow record = records.get(0);
            if (!record.requestHash().equals(requestHash)) throw ApiException.conflict("IDEMPOTENCY_KEY_REUSED", "This idempotency key was already used for a different request");
            if (!"COMPLETED".equals(record.state()) || record.responseBody() == null)
                throw ApiException.conflict("REQUEST_IN_PROGRESS", "A request with this idempotency key is still being processed");
            try { return mapper.readValue(record.responseBody(), TransferDtos.TransferResponse.class); }
            catch (Exception ex) { throw new IllegalStateException("Stored idempotency response could not be read", ex); }
        }

        // Lock both wallets in stable UUID order to prevent opposite-direction deadlocks.
        List<WalletRow> wallets = jdbc.query("select id,user_id,currency,available_balance,status from wallets where id in (?,?) order by id for update",
                (rs,n) -> new WalletRow(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getString("currency").trim(), rs.getBigDecimal("available_balance"), rs.getString("status")),
                request.sourceWalletId(), request.destinationWalletId());
        if (wallets.size() != 2) throw ApiException.notFound("WALLET_NOT_FOUND", "One or both wallets were not found");
        Map<UUID, WalletRow> byId = new HashMap<>(); wallets.forEach(w -> byId.put(w.id(), w));
        WalletRow source = byId.get(request.sourceWalletId());
        WalletRow destination = byId.get(request.destinationWalletId());
        if (!source.userId().equals(ownerId)) throw ApiException.forbidden("WALLET_ACCESS_DENIED", "You do not own the source wallet");
        if (!"ACTIVE".equals(source.status()) || !"ACTIVE".equals(destination.status()))
            throw ApiException.conflict("WALLET_NOT_ACTIVE", "Both wallets must be active");
        if (!source.currency().equals(destination.currency())) throw ApiException.badRequest("CURRENCY_MISMATCH", "Wallet currencies must match");
        if (request.amount().compareTo(source.balance()) > 0) throw ApiException.badRequest("INSUFFICIENT_FUNDS", "Insufficient wallet balance");

        UUID transferId = UUID.randomUUID();
        int debited = jdbc.update("update wallets set available_balance=available_balance-?, version=version+1 where id=? and available_balance>=?", request.amount(), source.id(), request.amount());
        if (debited != 1) throw ApiException.badRequest("INSUFFICIENT_FUNDS", "Insufficient wallet balance");
        jdbc.update("update wallets set available_balance=available_balance+?, version=version+1 where id=?", request.amount(), destination.id());
        jdbc.update("insert into transfers(id,source_wallet_id,destination_wallet_id,amount,currency,status,reference,completed_at) values (?,?,?,?,?,'COMPLETED',?,current_timestamp)",
                transferId, source.id(), destination.id(), request.amount(), source.currency(), request.reference());
        jdbc.update("insert into ledger_entries(id,transfer_id,wallet_id,entry_type,amount,currency) values (?,?,?,?,?,?)",
                UUID.randomUUID(), transferId, source.id(), "DEBIT", request.amount(), source.currency());
        jdbc.update("insert into ledger_entries(id,transfer_id,wallet_id,entry_type,amount,currency) values (?,?,?,?,?,?)",
                UUID.randomUUID(), transferId, destination.id(), "CREDIT", request.amount(), source.currency());
        jdbc.update("insert into audit_logs(id,actor_user_id,action,entity_type,entity_id,outcome,metadata) values (?,?,?,?,?,'SUCCESS', cast(? as jsonb))",
                UUID.randomUUID(), ownerId, "WALLET_TRANSFER", "TRANSFER", transferId,
                "{\"amount\":\"" + request.amount().toPlainString() + "\",\"currency\":\"" + source.currency() + "\"}");

        TransferDtos.TransferResponse response = new TransferDtos.TransferResponse(transferId.toString(), source.id().toString(), destination.id().toString(), request.amount(), source.currency(), "COMPLETED", Instant.now().toString());
        try {
            String body = mapper.writeValueAsString(response);
            jdbc.update("update idempotency_records set state='COMPLETED',response_status=201,response_body=cast(? as jsonb) where id=?", body, reservationId);
        } catch (Exception ex) { throw new IllegalStateException("Could not store idempotency response", ex); }
        return response;
    }

    public TransferDtos.TransferResponse get(UUID ownerId, UUID transferId) {
        var rows = jdbc.query("select t.id,t.source_wallet_id,t.destination_wallet_id,t.amount,t.currency,t.status,t.created_at from transfers t join wallets s on s.id=t.source_wallet_id join wallets d on d.id=t.destination_wallet_id where t.id=? and (s.user_id=? or d.user_id=?)",
                (rs,n) -> new TransferDtos.TransferResponse(rs.getObject("id", UUID.class).toString(), rs.getObject("source_wallet_id", UUID.class).toString(), rs.getObject("destination_wallet_id", UUID.class).toString(), rs.getBigDecimal("amount"), rs.getString("currency").trim(), rs.getString("status"), rs.getTimestamp("created_at").toInstant().toString()), transferId, ownerId, ownerId);
        if (rows.isEmpty()) throw ApiException.notFound("TRANSFER_NOT_FOUND", "Transfer was not found");
        return rows.get(0);
    }

    public List<TransferDtos.TransferResponse> history(UUID ownerId, int limit, int offset) {
        int safeLimit = Math.max(1, Math.min(limit, 100)); int safeOffset = Math.max(0, offset);
        return jdbc.query("select distinct t.id,t.source_wallet_id,t.destination_wallet_id,t.amount,t.currency,t.status,t.created_at from transfers t join wallets s on s.id=t.source_wallet_id join wallets d on d.id=t.destination_wallet_id where s.user_id=? or d.user_id=? order by t.created_at desc limit ? offset ?",
                (rs,n) -> new TransferDtos.TransferResponse(rs.getObject("id", UUID.class).toString(), rs.getObject("source_wallet_id", UUID.class).toString(), rs.getObject("destination_wallet_id", UUID.class).toString(), rs.getBigDecimal("amount"), rs.getString("currency").trim(), rs.getString("status"), rs.getTimestamp("created_at").toInstant().toString()), ownerId, ownerId, safeLimit, safeOffset);
    }

    public List<TransferDtos.LedgerEntryResponse> ledger(UUID ownerId, UUID walletId, int limit, int offset) {
        Integer owned = jdbc.queryForObject("select count(*) from wallets where id=? and user_id=?", Integer.class, walletId, ownerId);
        if (owned == null || owned == 0) throw ApiException.notFound("WALLET_NOT_FOUND", "Wallet was not found");
        return jdbc.query("select le.id,le.transfer_id,le.wallet_id,le.entry_type,le.amount,le.currency,le.created_at from ledger_entries le where le.wallet_id=? order by le.created_at desc limit ? offset ?",
                (rs,n) -> new TransferDtos.LedgerEntryResponse(rs.getObject("id", UUID.class).toString(), rs.getObject("transfer_id", UUID.class).toString(), rs.getObject("wallet_id", UUID.class).toString(), rs.getString("entry_type"), rs.getBigDecimal("amount"), rs.getString("currency").trim(), rs.getTimestamp("created_at").toInstant().toString()), walletId, Math.max(1,Math.min(limit,100)), Math.max(0,offset));
    }
    private String hash(String input) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    private record WalletRow(UUID id, UUID userId, String currency, BigDecimal balance, String status) {}
    private record IdempotencyRow(String requestHash, String state, String responseBody) {}
}
