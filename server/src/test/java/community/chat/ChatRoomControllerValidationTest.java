package community.chat;

import com.amazonaws.services.s3.AmazonS3Client;
import community.board.service.S3Service;
import community.chat.controller.ChatRoomController;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.AiChatRoomService;
import community.chat.service.ChatService;
import community.exception.ExceptionController;
import community.member.mapper.MemberMapper;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatRoomControllerValidationTest {

    @Test
    void messagesRejectsNonPositiveRoomIdBeforeAuthOrQuery() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(get("/chat/room/0/messages"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fixture.memberService, fixture.chatService);
    }

    @Test
    void readRoomRejectsNonPositiveRoomIdBeforeAuthOrQuery() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(patch("/chat/room/0/read"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fixture.memberService, fixture.chatRoomMemberRepository);
    }

    @Test
    void inviteRejectsNonPositiveRoomIdBeforeAuthOrQuery() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(post("/chat/room/-1/invite")
                        .contentType("application/json")
                        .content("[2,3]"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fixture.memberService, fixture.chatRoomRepository, fixture.chatRoomMemberRepository);
    }

    @Test
    void leaveRejectsNonPositiveRoomIdBeforeAuthOrServiceCall() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(delete("/chat/room/0/leave"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fixture.memberService, fixture.chatService);
    }

    @Test
    void fileUploadRejectsNonPositiveRoomIdBeforeS3Upload() throws Exception {
        Fixture fixture = fixture();
        MockMultipartFile file = new MockMultipartFile("file", "chat.png", "image/png", "image".getBytes());

        fixture.mockMvc.perform(multipart("/chat/room/0/file").file(file))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fixture.memberService, fixture.s3Service);
    }

    private Fixture fixture() {
        ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
        ChatRoomMemberRepository chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
        ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
        MemberService memberService = mock(MemberService.class);
        ChatService chatService = mock(ChatService.class);
        AiChatRoomService aiChatRoomService = mock(AiChatRoomService.class);
        S3Service s3Service = mock(S3Service.class);
        MemberMapper memberMapper = mock(MemberMapper.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatRoomController rawController = new ChatRoomController(
                chatRoomRepository,
                chatRoomMemberRepository,
                chatMessageRepository,
                memberService,
                chatService,
                aiChatRoomService,
                s3Service,
                memberMapper,
                amazonS3Client
        );
        ReflectionTestUtils.setField(rawController, "s3Bucket", "upload-files");
        Object controller = methodValidatedController(rawController);
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .setControllerAdvice(new ExceptionController())
                .build();

        return new Fixture(
                mockMvc,
                chatRoomRepository,
                chatRoomMemberRepository,
                memberService,
                chatService,
                s3Service
        );
    }

    private Object methodValidatedController(ChatRoomController controller) {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        MethodValidationPostProcessor processor = new MethodValidationPostProcessor();
        processor.setValidator(validator);
        processor.setProxyTargetClass(true);
        processor.afterPropertiesSet();
        return processor.postProcessAfterInitialization(controller, "chatRoomController");
    }

    private static class Fixture {
        private final MockMvc mockMvc;
        private final ChatRoomRepository chatRoomRepository;
        private final ChatRoomMemberRepository chatRoomMemberRepository;
        private final MemberService memberService;
        private final ChatService chatService;
        private final S3Service s3Service;

        private Fixture(MockMvc mockMvc,
                        ChatRoomRepository chatRoomRepository,
                        ChatRoomMemberRepository chatRoomMemberRepository,
                        MemberService memberService,
                        ChatService chatService,
                        S3Service s3Service) {
            this.mockMvc = mockMvc;
            this.chatRoomRepository = chatRoomRepository;
            this.chatRoomMemberRepository = chatRoomMemberRepository;
            this.memberService = memberService;
            this.chatService = chatService;
            this.s3Service = s3Service;
        }
    }
}
