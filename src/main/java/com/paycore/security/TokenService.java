package com.paycore.security;

import com.paycore.config.PayCoreProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class TokenService {
    private final SecretKey key;
    private final PayCoreProperties properties;
    public TokenService(PayCoreProperties properties) {
        this.properties = properties;
        byte[] bytes = properties.getSecurity().getJwtSecret().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET must contain at least 32 bytes");
        this.key = Keys.hmacShaKeyFor(bytes);
    }
    public String createAccessToken(UUID userId, String role) {
        Instant now = Instant.now();
        return Jwts.builder().subject(userId.toString()).claim("role", role)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(properties.getSecurity().getAccessTokenMinutes() * 60)))
                .id(UUID.randomUUID().toString()).signWith(key).compact();
    }
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
