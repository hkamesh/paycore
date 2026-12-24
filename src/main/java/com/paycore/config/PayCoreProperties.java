package com.paycore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "paycore")
public class PayCoreProperties {
    private final Security security = new Security();
    private final Cors cors = new Cors();
    public Security getSecurity() { return security; }
    public Cors getCors() { return cors; }
    public static class Security {
        private String jwtSecret;
        private long accessTokenMinutes = 15;
        private long refreshTokenDays = 14;
        public String getJwtSecret() { return jwtSecret; }
        public void setJwtSecret(String value) { this.jwtSecret = value; }
        public long getAccessTokenMinutes() { return accessTokenMinutes; }
        public void setAccessTokenMinutes(long value) { this.accessTokenMinutes = value; }
        public long getRefreshTokenDays() { return refreshTokenDays; }
        public void setRefreshTokenDays(long value) { this.refreshTokenDays = value; }
    }
    public static class Cors {
        private String allowedOrigins = "http://localhost:3000,http://localhost:5173";
        public String getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(String value) { this.allowedOrigins = value; }
    }
}
