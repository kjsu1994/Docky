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
import community.common.dto.MultiResponseDto;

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
     * 梨꾪똿 ?뚯씪 ?낅줈??
     */
    @PostMapping("/room/{roomId}/file")
    public ResponseEntity uploadChatFile(@PathVariable Long roomId, @RequestParam("file") MultipartFile file) throws Exception {
        String fileUrl = s3Service.uploadEditorImage(file); // S3Service???대?吏 ?낅줈???ъ궗??
        return new ResponseEntity<>(fileUrl, HttpStatus.OK);
    }

    /**
     * ?쎌쓬 泥섎━ (???쎌? 硫붿떆吏 ??珥덇린??
     */
    @PatchMapping("/room/{roomId}/read")
    public ResponseEntity readRoom(@PathVariable Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        ChatRoomMember roomMember = chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, loginMember.getMemberId())
                .orElseThrow(() -> new RuntimeException("梨꾪똿諛?硫ㅻ쾭媛 ?꾨떃?덈떎."));

        roomMember.resetUnreadCount();
        chatRoomMemberRepository.save(roomMember);

        return new ResponseEntity<>(HttpStatus.OK);
    }

    /**
     * 梨꾪똿諛??앹꽦
     */
    @Transactional
    @PostMapping("/room")
    public ResponseEntity createRoom(@RequestBody ChatRoomDto.Post post) {
        Member loginMember = memberService.loginMemberFindByToken();

        // 1. 諛??앹꽦 諛????
        ChatRoom room = ChatRoom.builder()
                .title(post.getTitle())
                .type(post.getType())
                .build();
        ChatRoom savedRoom = chatRoomRepository.save(room);

        // 2. 諛?李몄뿬??異붽? (?묒꽦??蹂몄씤 ?ы븿)
        ChatRoomMember creatorMember = ChatRoomMember.builder()
                .chatRoom(savedRoom)
                .member(loginMember)
                .build();
        chatRoomMemberRepository.save(creatorMember);

        // 3. 珥덈?諛쏆? ?ㅻⅨ 李몄뿬?먮뱾 異붽? (蹂몄씤??以묐났?섏? ?딄쾶 泥섎━)
        if (post.getMemberIds() != null) {
            for (Long memberId : post.getMemberIds()) {
                if (memberId == loginMember.getMemberId()) continue; // 蹂몄씤? ?대? ?꾩뿉??異붽???
                
                Member member = memberService.findVerifiedMember(memberId);
                ChatRoomMember roomMember = ChatRoomMember.builder()
                        .chatRoom(savedRoom)
                        .member(member)
                        .build();
                chatRoomMemberRepository.save(roomMember);
            }
        }

        // 4. Redis ?좏뵿 珥덇린??
        chatService.enterChatRoom(savedRoom.getChatRoomId());

        return new ResponseEntity<>(savedRoom.getChatRoomId(), HttpStatus.CREATED);
    }

    /**
     * 梨꾪똿諛?硫ㅻ쾭 珥덈?
     */
    @PostMapping("/room/{roomId}/invite")
    public ResponseEntity inviteMember(@PathVariable Long roomId, @RequestBody List<Long> memberIds) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("梨꾪똿諛⑹쓣 李얠쓣 ???놁뒿?덈떎."));

        for (Long memberId : memberIds) {
            // ?대? 李몄뿬 以묒씤吏 ?뺤씤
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
     * 梨꾪똿諛??섍?湲?
     */
    @DeleteMapping("/room/{roomId}/leave")
    public ResponseEntity leaveRoom(@PathVariable Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        chatService.leaveChatRoom(roomId, loginMember);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    /**
     * 梨꾪똿諛?硫ㅻ쾭 紐⑸줉 議고쉶
     */
    @GetMapping("/room/{roomId}/members")
    public ResponseEntity getRoomMembers(@PathVariable Long roomId) {
        List<ChatRoomMember> roomMembers = chatRoomMemberRepository.findByChatRoomChatRoomId(roomId);

        List<MemberDto.Response> responses = roomMembers.stream()
                .map(rm -> {
                    Member member = rm.getMember();
                    // ??궧/?덈꺼 ?뺣낫 ?쒖쇅?섍퀬 湲곕낯 ?뺣낫留?留ㅽ븨
                    return memberMapper.memberToMemberResponse(member, null);
                })
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
    }

    /**
     * 梨꾪똿 ?댁뿭 議고쉶
     */
    @GetMapping("/room/{roomId}/messages")
    public ResponseEntity getMessages(@PathVariable Long roomId,
                                      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<ChatMessageDto> messagePage = chatService.getMessages(roomId, pageable);
        List<ChatMessageDto> messages = messagePage.getContent();

        return new ResponseEntity<>(new MultiResponseDto<>(messages, messagePage), HttpStatus.OK);
    }

    /**
     * ?섏쓽 梨꾪똿諛?紐⑸줉 議고쉶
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
