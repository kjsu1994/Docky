package community.member;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MemberReactivationIntegrationTest {
    private static final Pattern CODE_PATTERN = Pattern.compile("\\b(\\d{6})\\b");
    private static final String EMAIL_COOLDOWN_KEY_PREFIX = "signup:email-verification:cooldown:";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    @MockBean
    private JavaMailSender javaMailSender;

    @Test
    @DisplayName("이메일 인증을 완료해야 회원가입이 진행된다")
    void signupRequiresVerifiedEmailBeforeCreation() throws Exception {
        String email = uniqueEmail("verified-user");

        Map<String, Object> signupRequest = new HashMap<>();
        signupRequest.put("email", email);
        signupRequest.put("name", "verified-name");
        signupRequest.put("phone", "010-3333-3333");
        signupRequest.put("password", "Verified123!");

        mockMvc.perform(post("/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(signupRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_VERIFICATION_REQUIRED"));

        completeEmailVerification(email);

        mockMvc.perform(post("/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(signupRequest)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("같은 이메일 인증코드는 쿨다운 동안 재요청할 수 없다")
    void emailVerificationSendShouldBeRateLimitedDuringCooldown() throws Exception {
        String email = uniqueEmail("cooldown-user");

        reset(javaMailSender);
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));

        Map<String, Object> sendRequest = new HashMap<>();
        sendRequest.put("email", email);

        mockMvc.perform(emailVerificationSendRequest(sendRequest, email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verification_sent").value(true));

        mockMvc.perform(emailVerificationSendRequest(sendRequest, email))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("EMAIL_VERIFICATION_REQUEST_RATE_LIMITED"));
    }

    @Test
    @DisplayName("인증코드를 5회 틀리면 추가 확인 요청이 차단된다")
    void emailVerificationConfirmShouldBeBlockedAfterFiveFailures() throws Exception {
        String email = uniqueEmail("verify-fail-user");

        reset(javaMailSender);
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));

        Map<String, Object> sendRequest = new HashMap<>();
        sendRequest.put("email", email);

        mockMvc.perform(emailVerificationSendRequest(sendRequest, email))
                .andExpect(status().isOk());

        for (int i = 0; i < 5; i++) {
            Map<String, Object> confirmRequest = new HashMap<>();
            confirmRequest.put("email", email);
            confirmRequest.put("code", "000000");

            mockMvc.perform(post("/members/email-verification/confirm")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(confirmRequest)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("EMAIL_VERIFICATION_CODE_INVALID"));
        }

        Map<String, Object> blockedRequest = new HashMap<>();
        blockedRequest.put("email", email);
        blockedRequest.put("code", "000000");

        mockMvc.perform(post("/members/email-verification/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blockedRequest)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("EMAIL_VERIFICATION_ATTEMPTS_EXCEEDED"));
    }

    @Test
    @DisplayName("탈퇴 회원은 이메일 인증 후 동일 이메일로 재가입할 수 있다")
    void withdrawnMemberCanRejoinByReactivation() throws Exception {
        String email = uniqueEmail("reactivate-user");
        String firstPassword = "FirstPass123!";
        String rejoinPassword = "SecondPass123!";

        Map<String, Object> firstJoinRequest = new HashMap<>();
        firstJoinRequest.put("email", email);
        firstJoinRequest.put("name", "first-name");
        firstJoinRequest.put("phone", "010-1111-1111");
        firstJoinRequest.put("password", firstPassword);

        completeEmailVerification(email);

        mockMvc.perform(post("/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstJoinRequest)))
                .andExpect(status().isCreated());

        Member firstJoined = memberRepository.findByEmail(email).orElseThrow();
        long originalMemberId = firstJoined.getMemberId();

        // 탈퇴는 물리 삭제 대신 상태 전환만 수행해 기존 연관 데이터를 유지한다.
        // Withdrawal keeps the row and flips status only so reactivation can reuse the same member id.
        mockMvc.perform(delete("/members").with(user(email).roles("USER")))
                .andExpect(status().isNoContent());

        Member withdrawn = memberRepository.findByEmail(email).orElseThrow();
        assertThat(withdrawn.getMemberStatus()).isEqualTo(Member.MemberStatus.MEMBER_QUIT);

        mockMvc.perform(get("/members/check-email").param("email", email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.data.duplicated").value(false));

        Map<String, Object> rejoinRequest = new HashMap<>();
        rejoinRequest.put("email", email);
        rejoinRequest.put("name", "second-name");
        rejoinRequest.put("phone", "010-2222-2222");
        rejoinRequest.put("password", rejoinPassword);

        redisTemplate.delete(EMAIL_COOLDOWN_KEY_PREFIX + email);
        completeEmailVerification(email);

        mockMvc.perform(post("/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejoinRequest)))
                .andExpect(status().isCreated());

        Member rejoined = memberRepository.findByEmail(email).orElseThrow();
        assertThat(rejoined.getMemberId()).isEqualTo(originalMemberId);
        assertThat(rejoined.getMemberStatus()).isEqualTo(Member.MemberStatus.MEMBER_ACTIVE);
        assertThat(rejoined.getName()).isEqualTo("second-name");
        assertThat(rejoined.getPhone()).isEqualTo("010-2222-2222");
        assertThat(passwordEncoder.matches(rejoinPassword, rejoined.getPassword())).isTrue();

        Map<String, Object> loginRequest = new HashMap<>();
        loginRequest.put("email", email);
        loginRequest.put("password", rejoinPassword);

        mockMvc.perform(post("/members/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(header().string("Authorization", org.hamcrest.Matchers.startsWith("Bearer ")));
    }

    private void completeEmailVerification(String email) throws Exception {
        reset(javaMailSender);
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));

        Map<String, Object> sendRequest = new HashMap<>();
        sendRequest.put("email", email);

        mockMvc.perform(emailVerificationSendRequest(sendRequest, email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verification_sent").value(true));

        ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(javaMailSender).send(mailCaptor.capture());

        String code = extractCode(mailCaptor.getValue().getText());

        Map<String, Object> confirmRequest = new HashMap<>();
        confirmRequest.put("email", email);
        confirmRequest.put("code", code);

        mockMvc.perform(post("/members/email-verification/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(confirmRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true));
    }

    private String extractCode(String mailBody) {
        Matcher matcher = CODE_PATTERN.matcher(mailBody == null ? "" : mailBody);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private MockHttpServletRequestBuilder emailVerificationSendRequest(Map<String, Object> sendRequest,
                                                                       String email) throws Exception {
        return post("/members/email-verification/send")
                .header("X-Forwarded-For", clientIpFor(email))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(sendRequest));
    }

    private String clientIpFor(String email) {
        int thirdOctet = Math.floorMod(email.hashCode(), 240) + 10;
        int fourthOctet = Math.floorMod((email + ":verification").hashCode(), 240) + 10;
        return "198.51." + thirdOctet + "." + fourthOctet;
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@test.com";
    }
}
