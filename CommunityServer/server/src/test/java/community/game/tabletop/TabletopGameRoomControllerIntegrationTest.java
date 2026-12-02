package community.game.tabletop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.ChatService;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
import community.game.tabletop.repository.TabletopGameRoomRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TabletopGameRoomControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private TabletopGameRoomRepository roomRepository;

    @Autowired
    private TabletopGameRoomMemberRepository roomMemberRepository;

    @Autowired
    private ChatRoomRepository chatRoomRepository;

    @Autowired
    private ChatRoomMemberRepository chatRoomMemberRepository;

    @MockBean
    private ChatService chatService;

    @MockBean
    private SimpMessagingTemplate messagingTemplate;

    @AfterEach
    void tearDown() {
        roomMemberRepository.deleteAll();
        roomRepository.deleteAll();
        chatRoomMemberRepository.deleteAll();
        chatRoomRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    @DisplayName("tabletop game APIs require authenticated users")
    void tabletopGameApisRequireAuthentication() throws Exception {
        mockMvc.perform(get("/game/catan/variants"))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest(name = "{0} {1} shared room flow")
    @CsvSource({
            "catan, BASE, 3, CATAN",
            "blokus, DUO, 2, BLOKUS",
            "mahe, BASE, 2, MAHE",
            "dalmuti, BASE, 4, DALMUTI",
            "citadels, BASE, 2, CITADELS"
    })
    @DisplayName("all new tabletop games support the shared create, code-join, ready, start, and state flow")
    void sharedRoomFlowWorksForAllNewTabletopGames(String gamePath,
                                                   String variantCode,
                                                   int playerCount,
                                                   String stateGameName) throws Exception {
        String hostEmail = uniqueEmail(gamePath + "-host");
        Member host = createMember(hostEmail, "방장");
        List<Member> guests = new ArrayList<>();
        for (int index = 2; index <= playerCount; index++) {
            guests.add(createMember(uniqueEmail(gamePath + "-guest-" + index), "게스트" + index));
        }

        Map<String, Object> createBody = Map.of(
                "title", gamePath + " 통합 테스트 방",
                "variant_code", variantCode,
                "turn_time_seconds", 45
        );

        String createResponse = mockMvc.perform(post("/game/{game-code}/rooms", gamePath)
                        .with(user(host.getEmail()).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.game_code").value(gamePath))
                .andExpect(jsonPath("$.variant_code").value(variantCode))
                .andExpect(jsonPath("$.room_code", notNullValue()))
                .andExpect(jsonPath("$.chat_room_id", notNullValue()))
                .andExpect(jsonPath("$.players", hasSize(1)))
                .andExpect(jsonPath("$.players[0].member_id").value(host.getMemberId()))
                .andExpect(jsonPath("$.players[0].seat_no").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode roomNode = objectMapper.readTree(createResponse);
        long roomId = roomNode.path("room_id").asLong();
        String roomCode = roomNode.path("room_code").asText();

        int expectedPlayers = 1;
        for (Member guest : guests) {
            expectedPlayers++;
            Map<String, Object> joinBody = Map.of("room_code", roomCode.toLowerCase());
            mockMvc.perform(post("/game/{game-code}/rooms/join-by-code", gamePath)
                            .with(user(guest.getEmail()).roles("USER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(joinBody)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.players", hasSize(expectedPlayers)))
                    .andExpect(jsonPath("$.players[" + (expectedPlayers - 1) + "].member_id").value(guest.getMemberId()))
                    .andExpect(jsonPath("$.players[" + (expectedPlayers - 1) + "].seat_no").value(expectedPlayers));
        }

        for (Member guest : guests) {
            mockMvc.perform(post("/game/{game-code}/rooms/{roomId}/ready", gamePath, roomId)
                            .with(user(guest.getEmail()).roles("USER")))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/game/{game-code}/rooms/{roomId}/start", gamePath, roomId)
                        .with(user(host.getEmail()).roles("USER")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/game/{game-code}/rooms/{roomId}/state", gamePath, roomId)
                        .with(user(host.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room.room_status").value("PLAYING"))
                .andExpect(jsonPath("$.room.players", hasSize(playerCount)))
                .andExpect(jsonPath("$.game_state.game").value(stateGameName))
                .andExpect(jsonPath("$.game_state.variant_code").value(variantCode));
    }

    @ParameterizedTest(name = "{0} solo AI start")
    @CsvSource({
            "six-nimmt, BASE, 2, SIX_NIMMT",
            "catan, BASE, 3, CATAN",
            "telestrations, BASE, 3, TELESTRATIONS",
            "dalmuti, BASE, 4, DALMUTI",
            "mafia, BASE, 5, MAFIA"
    })
    @DisplayName("reported tabletop games can start with one host and AI-filled seats")
    void soloAiStartWorksForReportedTabletopGames(String gamePath,
                                                  String variantCode,
                                                  int minPlayers,
                                                  String stateGameName) throws Exception {
        Member host = createMember(uniqueEmail(gamePath + "-solo-host"), "방장");
        long roomId = createRoom(gamePath, variantCode, host).path("room_id").asLong();

        mockMvc.perform(post("/game/{game-code}/rooms/{roomId}/start", gamePath, roomId)
                        .with(user(host.getEmail()).roles("USER")))
                .andExpect(status().isOk());

        String stateResponse = mockMvc.perform(get("/game/{game-code}/rooms/{roomId}/state", gamePath, roomId)
                        .with(user(host.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room.room_status").value("PLAYING"))
                .andExpect(jsonPath("$.room.players", hasSize(1)))
                .andExpect(jsonPath("$.game_state.game").value(stateGameName))
                .andExpect(jsonPath("$.game_state.variant_code").value(variantCode))
                .andExpect(jsonPath("$.game_state.player_count").value(minPlayers))
                .andExpect(jsonPath("$.game_state.bot_seat_nos", hasSize(minPlayers - 1)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        List<Integer> botSeatNos = new ArrayList<>();
        objectMapper.readTree(stateResponse).path("game_state").path("bot_seat_nos")
                .forEach(seatNo -> botSeatNos.add(seatNo.asInt()));
        assertThat(botSeatNos).allSatisfy(seatNo -> assertThat(seatNo).isBetween(2, minPlayers));
    }

    @ParameterizedTest(name = "{0} multiplayer start")
    @CsvSource({
            "six-nimmt, BASE, 2, SIX_NIMMT",
            "catan, BASE, 3, CATAN",
            "telestrations, BASE, 3, TELESTRATIONS",
            "dalmuti, BASE, 4, DALMUTI",
            "mafia, BASE, 5, MAFIA"
    })
    @DisplayName("reported tabletop games still start with real multiplayer seats")
    void multiplayerStartStillWorksForReportedTabletopGames(String gamePath,
                                                            String variantCode,
                                                            int playerCount,
                                                            String stateGameName) throws Exception {
        Member host = createMember(uniqueEmail(gamePath + "-multi-host"), "방장");
        JsonNode roomNode = createRoom(gamePath, variantCode, host);
        long roomId = roomNode.path("room_id").asLong();
        String roomCode = roomNode.path("room_code").asText();

        for (int index = 2; index <= playerCount; index++) {
            Member guest = createMember(uniqueEmail(gamePath + "-multi-guest-" + index), "게스트" + index);
            joinRoomByCode(gamePath, roomCode, guest);
            mockMvc.perform(post("/game/{game-code}/rooms/{roomId}/ready", gamePath, roomId)
                            .with(user(guest.getEmail()).roles("USER")))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/game/{game-code}/rooms/{roomId}/start", gamePath, roomId)
                        .with(user(host.getEmail()).roles("USER")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/game/{game-code}/rooms/{roomId}/state", gamePath, roomId)
                        .with(user(host.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room.room_status").value("PLAYING"))
                .andExpect(jsonPath("$.room.players", hasSize(playerCount)))
                .andExpect(jsonPath("$.game_state.game").value(stateGameName))
                .andExpect(jsonPath("$.game_state.variant_code").value(variantCode))
                .andExpect(jsonPath("$.game_state.player_count").value(playerCount))
                .andExpect(jsonPath("$.game_state.bot_seat_nos", hasSize(0)));
    }

    @Test
    @DisplayName("tabletop start accepts requested AI bot count with real players")
    void startWithRequestedAiBotsWorksForMixedHumanAndAiRoom() throws Exception {
        Member host = createMember(uniqueEmail("catan-mixed-ai-host"), "방장");
        JsonNode roomNode = createRoom("catan", "BASE", host);
        long roomId = roomNode.path("room_id").asLong();
        String roomCode = roomNode.path("room_code").asText();

        Member guest = createMember(uniqueEmail("catan-mixed-ai-guest"), "게스트");
        joinRoomByCode("catan", roomCode, guest);
        mockMvc.perform(post("/game/{game-code}/rooms/{roomId}/ready", "catan", roomId)
                        .with(user(guest.getEmail()).roles("USER")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/game/{game-code}/rooms/{roomId}/start", "catan", roomId)
                        .with(user(host.getEmail()).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("bot_count", 2))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/game/{game-code}/rooms/{roomId}/state", "catan", roomId)
                        .with(user(host.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room.room_status").value("PLAYING"))
                .andExpect(jsonPath("$.room.players", hasSize(2)))
                .andExpect(jsonPath("$.game_state.game").value("CATAN"))
                .andExpect(jsonPath("$.game_state.player_count").value(4))
                .andExpect(jsonPath("$.game_state.bot_seat_nos", hasSize(2)));
    }

    private JsonNode createRoom(String gamePath, String variantCode, Member host) throws Exception {
        Map<String, Object> createBody = Map.of(
                "title", gamePath + " 통합 테스트 방",
                "variant_code", variantCode,
                "turn_time_seconds", 45
        );
        String createResponse = mockMvc.perform(post("/game/{game-code}/rooms", gamePath)
                        .with(user(host.getEmail()).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.game_code").value(gamePath))
                .andExpect(jsonPath("$.variant_code").value(variantCode))
                .andExpect(jsonPath("$.players", hasSize(1)))
                .andExpect(jsonPath("$.players[0].member_id").value(host.getMemberId()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(createResponse);
    }

    private void joinRoomByCode(String gamePath, String roomCode, Member guest) throws Exception {
        Map<String, Object> joinBody = Map.of("room_code", roomCode.toLowerCase());
        mockMvc.perform(post("/game/{game-code}/rooms/join-by-code", gamePath)
                        .with(user(guest.getEmail()).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinBody)))
                .andExpect(status().isOk());
    }

    private Member createMember(String email, String name) {
        Member member = new Member();
        member.setEmail(email);
        member.setName(name);
        member.setPassword("encoded-password");
        member.setRoles(List.of("ROLE_USER"));
        return memberRepository.save(member);
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@test.com";
    }
}
