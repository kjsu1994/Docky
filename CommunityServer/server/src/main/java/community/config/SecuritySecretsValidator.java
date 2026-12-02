package community.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class SecuritySecretsValidator {
    private static final Set<String> STRICT_PROFILES = Set.of("docker", "prod", "production");
    private static final Set<String> INSECURE_JWT_SECRETS = Set.of(
            "local-development-jwt-secret-change-me-32bytes-minimum",
            "jkdlsjvglkawljvajsdlkvgdjasigoweaisdnkjvnsadlkvnaskl="
    );
    private static final Set<String> INSECURE_GOOGLE_CLIENT_IDS = Set.of(
            "local-google-client-id"
    );
    private static final Set<String> INSECURE_GOOGLE_CLIENT_SECRETS = Set.of(
            "local-google-client-secret"
    );
    private static final Set<String> INSECURE_S3_ACCESS_KEYS = Set.of(
            "local-minio-access",
            "admin"
    );
    private static final Set<String> INSECURE_S3_SECRET_KEYS = Set.of(
            "local-minio-secret-change-me",
            "admin1234"
    );

    private final Environment environment;

    @PostConstruct
    void validateStrictProfileSecrets() {
        if (!isStrictProfile()) {
            log.warn("Security secret strict validation is relaxed because active profile is not docker/prod.");
            return;
        }

        requireSecret("jwt.secret-key", "jwt.secret-key", 32, INSECURE_JWT_SECRETS);
        requireSecret("spring.security.oauth2.client.registration.google.clientId",
                "google oauth client id", 8, INSECURE_GOOGLE_CLIENT_IDS);
        requireSecret("spring.security.oauth2.client.registration.google.clientSecret",
                "google oauth client secret", 8, INSECURE_GOOGLE_CLIENT_SECRETS);
        requireSecret("cloud.aws.s3.credentials.access-key",
                "s3 access key", 3, INSECURE_S3_ACCESS_KEYS);
        requireSecret("cloud.aws.s3.credentials.secret-key",
                "s3 secret key", 8, INSECURE_S3_SECRET_KEYS);
        requireStrictCorsOrigins();
    }

    private boolean isStrictProfile() {
        return Arrays.stream(environment.getActiveProfiles())
                .map(profile -> profile.toLowerCase(Locale.ROOT))
                .anyMatch(STRICT_PROFILES::contains);
    }

    private void requireSecret(String propertyName,
                               String displayName,
                               int minBytes,
                               Set<String> insecureValues) {
        String value = environment.getProperty(propertyName);
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException(displayName + " must be configured for docker/prod profile.");
        }
        String trimmed = value.trim();
        if (trimmed.getBytes(StandardCharsets.UTF_8).length < minBytes || insecureValues.contains(trimmed)) {
            throw new IllegalStateException(displayName + " is using an insecure default value.");
        }
    }

    private void requireStrictCorsOrigins() {
        String configured = environment.getProperty("app.cors.allowed-origin-patterns");
        if (!StringUtils.hasText(configured)) {
            throw new IllegalStateException("cors allowed origins must be configured for docker/prod profile.");
        }

        int validOriginCount = 0;
        for (String rawOrigin : configured.split(",")) {
            String origin = rawOrigin == null ? "" : rawOrigin.trim();
            if (!StringUtils.hasText(origin)) {
                continue;
            }

            validOriginCount += 1;
            String normalized = origin.toLowerCase(Locale.ROOT);
            if (origin.contains("*")
                    || normalized.contains("localhost")
                    || normalized.contains("127.0.0.1")
                    || !normalized.startsWith("https://")) {
                throw new IllegalStateException("cors allowed origins must use explicit https production origins.");
            }
        }

        if (validOriginCount == 0) {
            throw new IllegalStateException("cors allowed origins must not be empty for docker/prod profile.");
        }
    }
}
