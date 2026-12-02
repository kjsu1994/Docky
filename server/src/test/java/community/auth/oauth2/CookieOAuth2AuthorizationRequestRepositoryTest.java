package community.auth.oauth2;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import javax.servlet.http.Cookie;

import static org.assertj.core.api.Assertions.assertThat;

class CookieOAuth2AuthorizationRequestRepositoryTest {

    private final CookieOAuth2AuthorizationRequestRepository repository = new CookieOAuth2AuthorizationRequestRepository();

    @Test
    @DisplayName("OAuth2 authorization request is saved in a signed HttpOnly cookie")
    void saveAndLoadAuthorizationRequestWithCookie() {
        OAuth2AuthorizationRequest authorizationRequest = authorizationRequest();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        request.addHeader("X-Forwarded-Proto", "https");
        MockHttpServletResponse response = new MockHttpServletResponse();

        repository.saveAuthorizationRequest(authorizationRequest, request, response);

        String setCookie = response.getHeader(HttpHeaders.SET_COOKIE);
        String rememberCookie = response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(value -> value.startsWith(CookieOAuth2AuthorizationRequestRepository.OAUTH2_REMEMBER_COOKIE_NAME + "="))
                .findFirst()
                .orElse("");
        assertThat(setCookie).contains("oauth2_auth_request=");
        assertThat(rememberCookie).contains(CookieOAuth2AuthorizationRequestRepository.OAUTH2_REMEMBER_COOKIE_NAME + "=false");
        assertThat(extractCookieValue(setCookie)).contains(".");
        assertThat(setCookie).contains("HttpOnly");
        assertThat(setCookie).contains("Secure");
        assertThat(setCookie).contains("SameSite=Lax");

        MockHttpServletRequest callbackRequest = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        callbackRequest.setCookies(new Cookie(
                CookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                extractCookieValue(setCookie)
        ));

        OAuth2AuthorizationRequest loaded = repository.loadAuthorizationRequest(callbackRequest);

        assertThat(loaded).isNotNull();
        assertThat(loaded.getState()).isEqualTo("state-value");
        assertThat(loaded.getRedirectUri()).isEqualTo("https://docky.co.kr/login/oauth2/code/google");
    }

    @Test
    @DisplayName("OAuth2 remember preference is preserved for the callback")
    void saveAndResolveRememberPreference() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        request.setParameter("remember", "true");
        MockHttpServletResponse response = new MockHttpServletResponse();

        repository.saveAuthorizationRequest(authorizationRequest(), request, response);

        String rememberCookie = response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(value -> value.startsWith(CookieOAuth2AuthorizationRequestRepository.OAUTH2_REMEMBER_COOKIE_NAME + "="))
                .findFirst()
                .orElseThrow();
        MockHttpServletRequest callbackRequest = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        callbackRequest.setCookies(new Cookie(
                CookieOAuth2AuthorizationRequestRepository.OAUTH2_REMEMBER_COOKIE_NAME,
                extractRememberCookieValue(rememberCookie)
        ));

        assertThat(repository.resolveRemember(callbackRequest)).isTrue();
    }

    @Test
    @DisplayName("OAuth2 callback expires authorization request cookie")
    void removeAuthorizationRequestExpiresCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        MockHttpServletResponse response = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(authorizationRequest(), request, response);

        MockHttpServletRequest callbackRequest = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        callbackRequest.setCookies(new Cookie(
                CookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                extractCookieValue(response.getHeader(HttpHeaders.SET_COOKIE))
        ));
        MockHttpServletResponse callbackResponse = new MockHttpServletResponse();

        OAuth2AuthorizationRequest removed = repository.removeAuthorizationRequest(callbackRequest, callbackResponse);

        assertThat(removed).isNotNull();
        assertThat(removed.getState()).isEqualTo("state-value");
        assertThat(callbackResponse.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
    }

    @Test
    @DisplayName("tampered OAuth2 authorization cookies are ignored")
    void tamperedAuthorizationRequestCookieIsIgnored() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        MockHttpServletResponse response = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(authorizationRequest(), request, response);

        String cookieValue = extractCookieValue(response.getHeader(HttpHeaders.SET_COOKIE));
        String tampered = cookieValue.substring(0, cookieValue.length() - 1)
                + (cookieValue.endsWith("A") ? "B" : "A");

        MockHttpServletRequest callbackRequest = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        callbackRequest.setCookies(new Cookie(
                CookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                tampered
        ));

        assertThat(repository.loadAuthorizationRequest(callbackRequest)).isNull();
    }

    private OAuth2AuthorizationRequest authorizationRequest() {
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .clientId("client-id")
                .redirectUri("https://docky.co.kr/login/oauth2/code/google")
                .state("state-value")
                .scope("email", "profile")
                .build();
    }

    private String extractCookieValue(String setCookie) {
        String prefix = CookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME + "=";
        String firstPart = setCookie.split(";", 2)[0];
        return firstPart.substring(prefix.length());
    }

    private String extractRememberCookieValue(String setCookie) {
        String prefix = CookieOAuth2AuthorizationRequestRepository.OAUTH2_REMEMBER_COOKIE_NAME + "=";
        String firstPart = setCookie.split(";", 2)[0];
        return firstPart.substring(prefix.length());
    }
}
