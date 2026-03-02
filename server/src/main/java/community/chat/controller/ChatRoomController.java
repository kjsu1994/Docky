package community.chat.controller;

import community.board.service.S3Service;
import community.chat.dto.ChatMessageDto;
import community.chat.dto.ChatRoomDto;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.ChatService;
import community.common.dto.MultiResponseDto;
import community.member.dto.MemberDto;
import community.member.entity.Member;
import community.member.mapper.MemberMapper;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@RestController
@RequestMapping("/chat")
public class ChatRoomController {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final MemberService memberService;
    private final ChatService chatService;
    private final S3Service s3Service;
    private final MemberMapper memberMapper;

    /**
     * 채팅방 파일 업로드
     */
    @PostMapping("/room/{roomId}/file")
    public ResponseEntity uploadChatFile(@PathVariable Long roomId, @RequestParam("file") MultipartFile file) throws Exception {
        String fileUrl = s3Service.uploadEditorImage(file); // S3Service를 재사용해 채팅 첨부 파일 URL을 반환한다.
        return new ResponseEntity<>(fileUrl, HttpStatus.OK);
    }

    /**
     * 채팅방 읽음 처리(해당 방의 unread count 초기화)
     */
    @PatchMapping("/room/{roomId}/read")
    public ResponseEntity readRoom(@PathVariable Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        ChatRoomMember roomMember = chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, loginMember.getMemberId())
                .orElseThrow(() -> new RuntimeException("채팅방 참여 정보를 찾을 수 없습니다."));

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
        Member loginMember = memberService.loginMemberFindByToken();

        // 1. 채팅방 기본 정보 생성
        ChatRoom room = ChatRoom.builder()
                .title(post.getTitle())
                .type(post.getType())
                .build();
        ChatRoom savedRoom = chatRoomRepository.save(room);

        // 2. 생성자를 채팅방 멤버로 추가한다. (중복 방지를 위해 명시적으로 저장)
        ChatRoomMember creatorMember = ChatRoomMember.builder()
                .chatRoom(savedRoom)
                .member(loginMember)
                .build();
        chatRoomMemberRepository.save(creatorMember);

        // 3. 요청 본문에 포함된 다른 멤버들도 방에 초대한다. (생성자는 중복 추가하지 않음)
        if (post.getMemberIds() != null) {
            for (Long memberId : post.getMemberIds()) {
                if (memberId == loginMember.getMemberId()) continue; // 생성자는 이미 추가했으므로 건너뛴다.

                Member member = memberService.findVerifiedMember(memberId);
                ChatRoomMember roomMember = ChatRoomMember.builder()
                        .chatRoom(savedRoom)
                        .member(member)
                        .build();
                chatRoomMemberRepository.save(roomMember);
            }
        }

        // 4. Redis 구독/발행 준비를 위해 채팅방 진입 처리를 호출한다.
        chatService.enterChatRoom(savedRoom.getChatRoomId());

        return new ResponseEntity<>(savedRoom.getChatRoomId(), HttpStatus.CREATED);
    }

    /**
     * 채팅방 멤버 초대
     */
    @PostMapping("/room/{roomId}/invite")
    public ResponseEntity inviteMember(@PathVariable Long roomId, @RequestBody List<Long> memberIds) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("채팅방을 찾을 수 없습니다."));

        for (Long memberId : memberIds) {
            // 이미 멤버인 사용자는 다시 추가하지 않는다.
            if (chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, memberId).isPresent()) {
                continue;
            }

            Member member = memberService.findVerifiedMember(memberId);
            ChatRoomMember roomMember = ChatRoomMember.builder()
                    .chatRoom(room)
                    .member(member)
                    .build();
            chatRoomMemberRepository.save(roomMember);
        }

        return new ResponseEntity<>(HttpStatus.OK);
    }

    /**
     * 채팅방 나가기
     */
    @DeleteMapping("/room/{roomId}/leave")
    public ResponseEntity leaveRoom(@PathVariable Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        chatService.leaveChatRoom(roomId, loginMember);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    /**
     * 채팅방 참여 멤버 목록 조회
     */
    @GetMapping("/room/{roomId}/members")
    public ResponseEntity getRoomMembers(@PathVariable Long roomId) {
        List<ChatRoomMember> roomMembers = chatRoomMemberRepository.findByChatRoomChatRoomId(roomId);

        List<MemberDto.Response> responses = roomMembers.stream()
                .map(rm -> {
                    Member member = rm.getMember();
                    // 레벨 정보는 여기서 필요 없으므로 null로 두고 기본 멤버 응답만 반환한다.
                    return memberMapper.memberToMemberResponse(member, null);
                })
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
    }

    /**
     * 채팅방 메시지 목록 조회
     */
    @GetMapping("/room/{roomId}/messages")
    public ResponseEntity getMessages(@PathVariable Long roomId,
                                      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<ChatMessageDto> messagePage = chatService.getMessages(roomId, pageable);
        List<ChatMessageDto> messages = messagePage.getContent();

        return new ResponseEntity<>(new MultiResponseDto<>(messages, messagePage), HttpStatus.OK);
    }

    /**
     * 내 채팅방 목록 조회
     */
    @GetMapping("/rooms")
    public ResponseEntity<List<ChatRoomDto.Response>> getMyRooms() {
        Member loginMember = memberService.loginMemberFindByToken();
        if (loginMember == null) {
            return new ResponseEntity<>(HttpStatus.UNAUTHORIZED);
        }

        List<ChatRoomMember> myRoomMembers = chatRoomMemberRepository.findByMemberMemberId(loginMember.getMemberId());

        List<ChatRoomDto.Response> responses = myRoomMembers.stream()
                .map(rm -> {
                    ChatRoom room = rm.getChatRoom();
                    return ChatRoomDto.Response.builder()
                            .chatRoomId(room.getChatRoomId())
                            .title(room.getTitle())
                            .type(room.getType())
                            .unreadCount(rm.getUnreadCount())
                            .build();
                })
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
    }
}
