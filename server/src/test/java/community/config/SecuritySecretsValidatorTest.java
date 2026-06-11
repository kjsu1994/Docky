package community.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecuritySecretsValidatorTest {

    @Test
    void localProfileAllowsDevelopmentFallbacks() {
        MockEnvironment environment = baseEnvironment();
        SecuritySecretsValidator validator = new SecuritySecretsValidator(environment);

        assertThatCode(validator::validateStrictProfileSecrets).doesNotThrowAnyException();
    }

    @Test
    void dockerProfileRejectsKnownInsecureFallbacks() {
        MockEnvironment environment = baseEnvironment();
        environment.setActiveProfiles("docker");
        SecuritySecretsValidator validator = new SecuritySecretsValidator(environment);

        assertThatThrownBy(validator::validateStrictProfileSecrets)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("jwt.secret-key");
    }

    @Test
    void dockerProfileAcceptsConfiguredSecrets() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("docker");
        environment.setProperty("jwt.secret-key", "test-jwt-secret-that-is-long-enough-for-hmac-validation");
        environment.setProperty("spring.security.oauth2.client.registration.google.clientId", "google-client-id");
        environment.setProperty("spring.security.oauth2.client.registration.google.clientSecret", "google-client-secret");
        environment.setProperty("cloud.aws.s3.credentials.access-key", "minio-user");
        environment.setProperty("cloud.aws.s3.credentials.secret-key", "minio-secret-value");
        environment.setProperty("app.cors.allowed-origin-patterns", "https://docky.co.kr,https://www.docky.co.kr");
        SecuritySecretsValidator validator = new SecuritySecretsValidator(environment);

        assertThatCode(validator::validateStrictProfileSecrets).doesNotThrowAnyException();
    }

    @Test
    void dockerProfileRejectsLocalhostCorsOrigins() {
        MockEnvironment environment = secureStrictEnvironment();
        environment.setProperty("app.cors.allowed-origin-patterns", "https://docky.co.kr,http://localhost:*");
        SecuritySecretsValidator validator = new SecuritySecretsValidator(environment);

        assertThatThrownBy(validator::validateStrictProfileSecrets)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cors allowed origins");
    }

    private MockEnvironment baseEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("jwt.secret-key", "local-development-jwt-secret-change-me-32bytes-minimum");
        environment.setProperty("spring.security.oauth2.client.registration.google.clientId", "local-google-client-id");
        environment.setProperty("spring.security.oauth2.client.registration.google.clientSecret", "local-google-client-secret");
        environment.setProperty("cloud.aws.s3.credentials.access-key", "local-minio-access");
        environment.setProperty("cloud.aws.s3.credentials.secret-key", "local-minio-secret-change-me");
        environment.setProperty("app.cors.allowed-origin-patterns", "https://docky.co.kr,http://localhost:*");
        return environment;
    }

    private MockEnvironment secureStrictEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("docker");
        environment.setProperty("jwt.secret-key", "test-jwt-secret-that-is-long-enough-for-hmac-validation");
        environment.setProperty("spring.security.oauth2.client.registration.google.clientId", "google-client-id");
        environment.setProperty("spring.security.oauth2.client.registration.google.clientSecret", "google-client-secret");
        environment.setProperty("cloud.aws.s3.credentials.access-key", "minio-user");
        environment.setProperty("cloud.aws.s3.credentials.secret-key", "minio-secret-value");
        environment.setProperty("app.cors.allowed-origin-patterns", "https://docky.co.kr");
        return environment;
    }
}
