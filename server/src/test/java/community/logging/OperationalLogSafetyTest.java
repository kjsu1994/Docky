package community.logging;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class OperationalLogSafetyTest {

    @Test
    void chatLogsDoNotExposeMessageBodyOrPrincipalEmail() throws IOException {
        String subscriber = readSource("community", "chat", "service", "RedisSubscriber.java");
        String controller = readSource("community", "chat", "controller", "ChatController.java");

        assertThat(subscriber)
                .doesNotContain("Redis Subscribe: room={}, msg={}")
                .doesNotContain("roomMessage.getMessage())")
                .doesNotContain("Redis 메시지 수신 에러: {}")
                .contains("messageLength");
        assertThat(controller)
                .doesNotContain("채팅 메시지 수신: room={}, principal={}")
                .contains("Chat message received. room={}, type={}");
    }

    @Test
    void authSuccessLogsDoNotExposeEmailNameRolesOrRedirectTokens() throws IOException {
        String formLoginHandler = readSource("community", "auth", "handler", "MemberAuthenticationSuccessHandler.java");
        String oauthHandler = readSource("community", "auth", "oauth2", "Oauth2MemberSuccessHandler.java");

        assertThat(formLoginHandler)
                .doesNotContain("# Authenticated successfully")
                .doesNotContain("name:{}, email: {}, role: {}")
                .contains("Login succeeded. memberId={}, roleCount={}");
        assertThat(oauthHandler)
                .doesNotContain("email={}, redirectPath={}")
                .contains("OAuth2 success redirect prepared. memberId={}");
    }

    @Test
    void externalNewsLogsDoNotExposeFullSearchUri() throws IOException {
        String naverClient = readSource("community", "naver", "service", "NaverClient.java");

        assertThat(naverClient)
                .doesNotContain("Naver Open API Request URI")
                .doesNotContain("Naver Open API 호출 중 에러 발생: {}")
                .contains("Naver news request prepared. queryLength={}");
    }

    @Test
    void locationLogsDoNotExposeFullAddressQueryCoordinatesOrDirectionsUri() throws IOException {
        String locationSearchService = readSource("community", "common", "location", "service", "LocationSearchService.java");
        String addressCoordinateService = readSource("community", "common", "location", "service", "AddressCoordinateService.java");
        String naverMapClient = readSource("community", "facility", "optimizer", "client", "NaverMapClient.java");

        assertThat(locationSearchService)
                .doesNotContain("Geocode upstream error. address={}")
                .doesNotContain("Address geocode call failed. query={}")
                .doesNotContain("Nearby place search failed. lat={}, lng={}, query={}")
                .doesNotContain("fallback skipped. query={}")
                .doesNotContain("suggest fallback failed. query={}")
                .contains("addressLength")
                .contains("queryLength");
        assertThat(addressCoordinateService)
                .doesNotContain("Address geocode skipped. address={}")
                .contains("Address geocode skipped. addressLength={}");
        assertThat(naverMapClient)
                .doesNotContain("Directions response body is empty. uri={}")
                .doesNotContain("Directions route not found. code={}, uri={}")
                .doesNotContain("Directions API call failed. uri={}, error={}")
                .doesNotContain("Geocoding API error: {}")
                .doesNotContain("Reverse geocoding API error: {}")
                .doesNotContain("Local search API error: {}")
                .contains("provider={}")
                .contains("errorType={}");
    }

    @Test
    void mailAndSecLogsDoNotExposeEmailOrFullExternalUrl() throws IOException {
        String signupVerificationService = readSource("community", "member", "service", "SignupVerificationService.java");
        String secEdgarInvestService = readSource("community", "invest", "service", "SecEdgarInvestService.java");
        String ollamaChatService = readSource("community", "ai", "service", "OllamaChatService.java");

        assertThat(signupVerificationService)
                .doesNotContain("Failed to send signup verification email. email={}")
                .contains("Failed to send signup verification email. emailDomain={}");
        assertThat(secEdgarInvestService)
                .doesNotContain("SEC EDGAR request failed. url={}, message={}")
                .contains("SEC EDGAR request failed. endpoint={}, errorType={}");
        assertThat(ollamaChatService)
                .doesNotContain("Ollama chat request failed. model={}, url={}")
                .contains("Ollama chat request failed. endpoint={}, modelLength={}, errorType={}");
    }

    @Test
    void authAndProviderFailureLogsUseMetadataInsteadOfRawExceptionMessages() throws IOException {
        String entryPoint = readSource("community", "auth", "handler", "MemberAuthenticationEntryPoint.java");
        String accessDeniedHandler = readSource("community", "auth", "handler", "MemberAccessDeniedHandler.java");
        String failureHandler = readSource("community", "auth", "handler", "MemberAuthenticationFailureHandler.java");
        String naverClient = readSource("community", "naver", "service", "NaverClient.java");
        String naverMapClient = readSource("community", "facility", "optimizer", "client", "NaverMapClient.java");
        String redisSubscriber = readSource("community", "chat", "service", "RedisSubscriber.java");
        String dartService = readSource("community", "invest", "service", "DartFinancialStatementService.java");

        assertThat(entryPoint)
                .doesNotContain("Unauthorized error happened: {}")
                .contains("Unauthorized request rejected. code={}, errorType={}");
        assertThat(accessDeniedHandler)
                .doesNotContain("Forbidden error happened: {}")
                .contains("Forbidden request rejected. code={}, errorType={}");
        assertThat(failureHandler)
                .doesNotContain("# Authentication failed: {}")
                .contains("Authentication failed. code={}, errorType={}");
        assertThat(naverClient)
                .doesNotContain("e.getMessage()")
                .contains("Naver news request failed. errorType={}");
        assertThat(naverMapClient)
                .doesNotContain("e.getMessage()")
                .contains("Geocoding API failed. queryLength={}, errorType={}")
                .contains("Reverse geocoding API failed. provider=NAVER_REVERSE_GEOCODE, errorType={}")
                .contains("Local search API failed. keywordLength={}, errorType={}");
        assertThat(redisSubscriber)
                .doesNotContain("log.error(\"Redis 메시지 수신 에러: {}\", e.getMessage())")
                .contains("Redis chat message receive failed. errorType={}");
        assertThat(dartService)
                .doesNotContain("status={}, message={}")
                .doesNotContain("DART 재무제표 API 오류가 발생했습니다: ")
                .doesNotContain("DART 배당 API 오류가 발생했습니다: ")
                .contains("status={}, messageLength={}")
                .contains("DART 재무제표 API 오류가 발생했습니다. 잠시 후 다시 시도해주세요.")
                .contains("DART 배당 API 오류가 발생했습니다. 잠시 후 다시 시도해주세요.");
    }

    @Test
    void queueLogsDoNotExposePrincipalEmailAnonymousIpOrRawQueueScore() throws IOException {
        String queueService = readSource("community", "queue", "service", "QueueService.java");

        assertThat(queueService)
                .doesNotContain("[QUEUE] user={}")
                .doesNotContain("[QUEUE-ANOMALY] metric={}, user={}")
                .doesNotContain("joined waiting queue score={}")
                .doesNotContain("restored queue score={}")
                .contains("actorType={}")
                .contains("actorHash={}");
    }

    private String readSource(String... segments) throws IOException {
        Path path = Path.of("src", "main", "java");
        for (String segment : segments) {
            path = path.resolve(segment);
        }
        return Files.readString(path);
    }
}
