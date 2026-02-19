package community.chat.controller;

import community.chat.dto.ChatRoomDto;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.ChatService;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

import community.board.service.S3Service;
import org.springframework.web.multipart.MultipartFile;

@RequiredArgsConstructor
@RestController
@RequestMapping("/chat")
public class ChatRoomController {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final MemberService memberService;
    private final ChatService chatService;
    private final S3Service s3Service;

    /**
     * 채팅 파일 업로드
     */
    @PostMapping("/room/{roomId}/file")
    public ResponseEntity uploadChatFile(@PathVariable Long roomId, @RequestParam("file") MultipartFile file) throws Exception {
        String fileUrl = s3Service.uploadEditorImage(file); // S3Service의 이미지 업로드 재사용
        return new ResponseEntity<>(fileUrl, HttpStatus.OK);
    }

    /**
     * 읽음 처리 (안 읽은 메시지 수 초기화)
     */
    @PatchMapping("/room/{roomId}/read")
    public ResponseEntity readRoom(@PathVariable Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        ChatRoomMember roomMember = chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, loginMember.getMemberId())
                .orElseThrow(() -> new RuntimeException("채팅방 멤버가 아닙니다."));

        roomMember.resetUnreadCount();
        chatRoomMemberRepository.save(roomMember);

        return new ResponseEntity<>(HttpStatus.OK);
    }

    /**
     * 채팅방 생성
     */
    @Transactional
    @PostMapping("/room")
    public ResponseEntity createRoom(@RequestBody ChatRoomDto.Post post) {
        // 1. 방 생성 및 저장
        ChatRoom room = ChatRoom.builder()
                .title(post.getTitle())
                .type(post.getType())
                .build();
        ChatRoom savedRoom = chatRoomRepository.save(room);

        // 2. 방 참여자 추가
        if (post.getMemberIds() != null) {
            for (Long memberId : post.getMemberIds()) {
                Member member = memberService.findVerifiedMember(memberId);
                ChatRoomMember roomMember = ChatRoomMember.builder()
                        .chatRoom(savedRoom)
                        .member(member)
                        .build();
                chatRoomMemberRepository.save(roomMember);
            }
        }

        // 3. Redis 토픽 초기화
        chatService.enterChatRoom(savedRoom.getChatRoomId());

        return new ResponseEntity<>(savedRoom.getChatRoomId(), HttpStatus.CREATED);
    }

    /**
     * 나의 채팅방 목록 조회
     */
    @GetMapping("/rooms")
    public ResponseEntity getMyRooms() {
        Member loginMember = memberService.loginMemberFindByToken();
        List<ChatRoomMember> myRoomMembers = chatRoomMemberRepository.findByMemberMemberId(loginMember.getMemberId());

        List<ChatRoomDto.Response> responses = myRoomMembers.stream()
                .map(rm -> ChatRoomDto.Response.builder()
                        .chatRoomId(rm.getChatRoom().getChatRoomId())
                        .title(rm.getChatRoom().getTitle())
                        .type(rm.getChatRoom().getType())
                        .unreadCount(rm.getUnreadCount())
                        .build())
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
    }
}
