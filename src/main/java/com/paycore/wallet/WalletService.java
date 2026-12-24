package com.paycore.wallet;

import com.paycore.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class WalletService {
    private final JdbcTemplate jdbc;
    public WalletService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Transactional
    public WalletDtos.WalletResponse create(UUID userId, WalletDtos.CreateWalletRequest request) {
        String currency = request.currency().toUpperCase();
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("insert into wallets(id,user_id,currency,available_balance,status) values (?,?,?,0,'ACTIVE')", id, userId, currency);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw ApiException.conflict("WALLET_EXISTS", "A wallet for this currency already exists");
        }
        return new WalletDtos.WalletResponse(id.toString(), currency, BigDecimal.ZERO.setScale(4), "ACTIVE");
    }
    public List<WalletDtos.WalletResponse> list(UUID userId) {
        return jdbc.query("select id,currency,available_balance,status from wallets where user_id=? order by created_at", (rs,n) ->
                new WalletDtos.WalletResponse(rs.getObject("id", UUID.class).toString(), rs.getString("currency").trim(), rs.getBigDecimal("available_balance"), rs.getString("status")), userId);
    }
    public WalletDtos.WalletResponse get(UUID userId, UUID walletId) {
        var rows = jdbc.query("select id,currency,available_balance,status from wallets where id=? and user_id=?", (rs,n) ->
                new WalletDtos.WalletResponse(rs.getObject("id", UUID.class).toString(), rs.getString("currency").trim(), rs.getBigDecimal("available_balance"), rs.getString("status")), walletId, userId);
        if (rows.isEmpty()) throw ApiException.notFound("WALLET_NOT_FOUND", "Wallet was not found");
        return rows.get(0);
    }
}
