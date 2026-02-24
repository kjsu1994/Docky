package community.member;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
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

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("탈퇴 회원은 동일 이메일 재가입 시 계정 복구 후 로그인 가능하다")
    void withdrawnMemberCanRejoinByReactivation() throws Exception {
        String email = "reactivate-user@test.com";
        String firstPassword = "FirstPass123!";
        String rejoinPassword = "SecondPass123!";

        Map<String, Object> firstJoinRequest = new HashMap<>();
        firstJoinRequest.put("email", email);
        firstJoinRequest.put("name", "first-name");
        firstJoinRequest.put("phone", "010-1111-1111");
        firstJoinRequest.put("password", firstPassword);

        mockMvc.perform(post("/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstJoinRequest)))
                .andExpect(status().isCreated());

        Member firstJoined = memberRepository.findByEmail(email).orElseThrow();
        long originalMemberId = firstJoined.getMemberId();

        // 회원탈퇴 API는 물리삭제가 아니라 MEMBER_QUIT 상태 변경을 기대한다.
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
}
