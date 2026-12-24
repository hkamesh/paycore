package com.paycore.auth;

import com.paycore.common.ApiException;
import com.paycore.config.PayCoreProperties;
import com.paycore.security.TokenService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final PayCoreProperties properties;
    private final SecureRandom random = new SecureRandom();

    public AuthService(JdbcTemplate jdbc, PasswordEncoder encoder, TokenService tokens, PayCoreProperties properties) {
        this.jdbc = jdbc; this.encoder = encoder; this.tokens = tokens; this.properties = properties;
    }

    @Transactional
    public AuthDtos.UserResponse register(AuthDtos.RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        Integer exists = jdbc.queryForObject("select count(*) from app_users where email = ?", Integer.class, email);
        if (exists != null && exists > 0) throw ApiException.conflict("EMAIL_EXISTS", "An account with this email already exists");
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("insert into app_users(id,email,password_hash,role,status) values (?,?,?,?,?)",
                    id, email, encoder.encode(request.password()), "CUSTOMER", "ACTIVE");
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            // The unique index is the final authority when two registrations race.
            throw ApiException.conflict("EMAIL_EXISTS", "An account with this email already exists");
        }
        return new AuthDtos.UserResponse(id.toString(), email, "CUSTOMER", "ACTIVE");
    }

    @Transactional
    public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        var users = jdbc.query("select id,email,password_hash,role,status from app_users where email = ?", (rs, n) -> new UserRow(
                rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("password_hash"), rs.getString("role"), rs.getString("status")), email);
        if (users.isEmpty() || !encoder.matches(request.password(), users.get(0).passwordHash()))
            throw ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect");
        UserRow user = users.get(0);
        if (!"ACTIVE".equals(user.status())) throw ApiException.forbidden("ACCOUNT_NOT_ACTIVE", "This account is not active");
        return issueTokens(user.id(), user.role());
    }

    @Transactional
    public AuthDtos.TokenResponse refresh(AuthDtos.RefreshRequest request) {
        String hash = sha256(request.refreshToken());
        var rows = jdbc.query("select rt.id,rt.user_id,rt.expires_at,rt.revoked_at,u.role,u.status from refresh_tokens rt join app_users u on u.id=rt.user_id where rt.token_hash=? for update of rt",
                (rs,n) -> new RefreshRow(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getTimestamp("expires_at").toInstant(), rs.getTimestamp("revoked_at") == null ? null : rs.getTimestamp("revoked_at").toInstant(), rs.getString("role"), rs.getString("status")), hash);
        if (rows.isEmpty()) throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is invalid");
        RefreshRow row = rows.get(0);
        if (row.revokedAt() != null || row.expiresAt().isBefore(Instant.now()) || !"ACTIVE".equals(row.status()))
            throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is expired or revoked");
        jdbc.update("update refresh_tokens set revoked_at=current_timestamp where id=?", row.id());
        return issueTokens(row.userId(), row.role());
    }

    @Transactional
    public void logout(AuthDtos.LogoutRequest request) {
        jdbc.update("update refresh_tokens set revoked_at=current_timestamp where token_hash=? and revoked_at is null", sha256(request.refreshToken()));
    }

    private AuthDtos.TokenResponse issueTokens(UUID userId, String role) {
        String access = tokens.createAccessToken(userId, role);
        byte[] bytes = new byte[48]; random.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = sha256(refresh);
        jdbc.update("insert into refresh_tokens(id,user_id,token_hash,expires_at) values (?,?,?,?)",
                UUID.randomUUID(), userId, hash, Instant.now().plusSeconds(properties.getSecurity().getRefreshTokenDays() * 86400));
        return new AuthDtos.TokenResponse(access, refresh, "Bearer", properties.getSecurity().getAccessTokenMinutes() * 60);
    }

    private String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }
    private record UserRow(UUID id, String email, String passwordHash, String role, String status) {}
    private record RefreshRow(UUID id, UUID userId, Instant expiresAt, Instant revokedAt, String role, String status) {}
}
