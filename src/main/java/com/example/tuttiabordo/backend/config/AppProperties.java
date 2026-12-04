package com.example.tuttiabordo.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Proprietà applicative tipizzate mappate sotto il prefisso {@code tuttiabordo.*}.
 */
@Component
@ConfigurationProperties(prefix = "tuttiabordo")
public class AppProperties {

    private final Jwt jwt = new Jwt();
    private final Tracking tracking = new Tracking();
    private final Seed seed = new Seed();

    public Jwt getJwt() {
        return jwt;
    }

    public Tracking getTracking() {
        return tracking;
    }

    public Seed getSeed() {
        return seed;
    }

    public static class Jwt {
        private String secret = "tuttiabordo-dev-secret-key-change-in-production-unisa-2026";
        private long expirationMillis = 43_200_000L;

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public long getExpirationMillis() {
            return expirationMillis;
        }

        public void setExpirationMillis(long expirationMillis) {
            this.expirationMillis = expirationMillis;
        }
    }

    public static class Tracking {
        private long staleVehicleTimeoutMillis = 180_000L;

        public long getStaleVehicleTimeoutMillis() {
            return staleVehicleTimeoutMillis;
        }

        public void setStaleVehicleTimeoutMillis(long staleVehicleTimeoutMillis) {
            this.staleVehicleTimeoutMillis = staleVehicleTimeoutMillis;
        }
    }

    public static class Seed {
        private boolean enabled = true;
        private String demoDriverUsername = "autista";
        private String demoDriverPassword = "unisa";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getDemoDriverUsername() {
            return demoDriverUsername;
        }

        public void setDemoDriverUsername(String demoDriverUsername) {
            this.demoDriverUsername = demoDriverUsername;
        }

        public String getDemoDriverPassword() {
            return demoDriverPassword;
        }

        public void setDemoDriverPassword(String demoDriverPassword) {
            this.demoDriverPassword = demoDriverPassword;
        }
    }
}
