package pt.ua.tqs.alocar.adapters.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * BR12: the key that signs the JWTs (env JWT_SECRET) and how long a token lasts. HS256 needs a key of
 * at least 256 bits (RFC 7518 §3.2), so the app refuses to start with a shorter one or none.
 */
@ConfigurationProperties("alocar.security")
public record SecurityProperties(String jwtSecret, @DefaultValue("8h") Duration tokenValidity) {

    static final int MIN_SECRET_BYTES = 32;

    public SecurityProperties {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("JWT_SECRET tem de ter pelo menos " + MIN_SECRET_BYTES + " bytes");
        }
    }

    /** Keeps the key out of logs and startup failure reports. */
    @Override
    public String toString() {
        return "SecurityProperties[jwtSecret=***, tokenValidity=" + tokenValidity + "]";
    }
}
