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

import community.chat.dto.ChatMessageDto;
import community.member.dto.MemberDto;
import community.member.mapper.MemberMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import community.globaldto.MultiResponseDto;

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
        Member loginMember = memberService.loginMemberFindByToken();

        // 1. 방 생성 및 저장
        ChatRoom room = ChatRoom.builder()
                .title(post.getTitle())
                .type(post.getType())
                .build();
        ChatRoom savedRoom = chatRoomRepository.save(room);

        // 2. 방 참여자 추가 (작성자 본인 포함)
        ChatRoomMember creatorMember = ChatRoomMember.builder()
                .chatRoom(savedRoom)
                .member(loginMember)
                .build();
        chatRoomMemberRepository.save(creatorMember);

        // 3. 초대받은 다른 참여자들 추가 (본인이 중복되지 않게 처리)
        if (post.getMemberIds() != null) {
            for (Long memberId : post.getMemberIds()) {
                if (memberId == loginMember.getMemberId()) continue; // 본인은 이미 위에서 추가함
                
                Member member = memberService.findVerifiedMember(memberId);
                ChatRoomMember roomMember = ChatRoomMember.builder()
                        .chatRoom(savedRoom)
                        .member(member)
                        .build();
                chatRoomMemberRepository.save(roomMember);
            }
        }

        // 4. Redis 토픽 초기화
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
            // 이미 참여 중인지 확인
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
     * 채팅방 멤버 목록 조회
     */
    @GetMapping("/room/{roomId}/members")
    public ResponseEntity getRoomMembers(@PathVariable Long roomId) {
        List<ChatRoomMember> roomMembers = chatRoomMemberRepository.findByChatRoomChatRoomId(roomId);

        List<MemberDto.Response> responses = roomMembers.stream()
                .map(rm -> {
                    Member member = rm.getMember();
                    // 랭킹/레벨 정보 제외하고 기본 정보만 매핑
                    return memberMapper.memberToMemberResponse(member, null);
                })
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
    }

    /**
     * 채팅 내역 조회
     */
    @GetMapping("/room/{roomId}/messages")
    public ResponseEntity getMessages(@PathVariable Long roomId,
                                      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<ChatMessageDto> messagePage = chatService.getMessages(roomId, pageable);
        List<ChatMessageDto> messages = messagePage.getContent();

        return new ResponseEntity<>(new MultiResponseDto<>(messages, messagePage), HttpStatus.OK);
    }

    /**
     * 나의 채팅방 목록 조회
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
