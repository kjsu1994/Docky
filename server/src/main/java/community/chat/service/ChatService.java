package community.chat.service;

import community.chat.dto.ChatMessageDto;
import community.chat.entity.ChatMessage;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class ChatService {
    private final ChatMessageRepository chatMessageRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final MemberService memberService;
    private final RedisPublisher redisPublisher;
    private final RedisSubscriber redisSubscriber;
    private final RedisMessageListenerContainer redisMessageListener;

    // 채팅방 ID별로 토픽(Topic)을 관리
    private Map<Long, ChannelTopic> topics = new HashMap<>();

    private final ChatRoomMemberRepository chatRoomMemberRepository;

    /**
     * 채팅방 나가기
     */
    @Transactional
    public void leaveChatRoom(Long roomId, Member member) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("채팅방을 찾을 수 없습니다."));

        // 1. 방 참여 정보 삭제
        ChatRoomMember roomMember = chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, member.getMemberId())
                .orElseThrow(() -> new RuntimeException("채팅방 참여 정보가 없습니다."));
        chatRoomMemberRepository.delete(roomMember);

        // 2. 퇴장 알림 메시지 생성 및 전송 (DB 저장 제외하고 실시간 알림만 원할 경우 save 제외 가능)
        // 여기서는 내역에도 남기기 위해 저장합니다.
        ChatMessageDto leaveMessage = ChatMessageDto.builder()
                .roomId(roomId)
                .senderId(member.getMemberId())
                .senderName(member.getName())
                .message(member.getName() + "님이 퇴장하셨습니다.")
                .type(ChatMessage.MessageType.LEAVE)
                .createdAt(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))
                .build();

        // Redis 발행 (실시간 알림)
        ChannelTopic topic = topics.get(roomId);
        if (topic != null) {
            redisPublisher.publish(topic, leaveMessage);
        }
    }

    /**
     * 채팅 내역 조회 (페이징)
     */
    @Transactional(readOnly = true)
    public Page<ChatMessageDto> getMessages(Long roomId, Pageable pageable) {
        Page<ChatMessage> messagePage = chatMessageRepository.findByChatRoomChatRoomIdOrderByCreatedAtDesc(roomId, pageable);
        
        return messagePage.map(msg -> ChatMessageDto.builder()
                .roomId(msg.getChatRoom().getChatRoomId())
                .senderId(msg.getSender().getMemberId())
                .senderName(msg.getSender().getName())
                .message(msg.getMessage())
                .type(msg.getType())
                .createdAt(msg.getCreatedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))
                .build());
    }

    /**
     * 메시지 전송 및 저장
     */
    @Transactional
    public void sendAndSaveMessage(ChatMessageDto messageDto) {
        ChatRoom room = chatRoomRepository.findById(messageDto.getRoomId())
                .orElseThrow(() -> new RuntimeException("채팅방을 찾을 수 없습니다."));
        Member sender = memberService.findVerifiedMember(messageDto.getSenderId());

        // 1. DB 저장 (즉시 반영하여 createdAt 확보)
        ChatMessage chatMessage = ChatMessage.builder()
                .type(messageDto.getType())
                .chatRoom(room)
                .sender(sender)
                .message(messageDto.getMessage())
                .build();
        chatMessage = chatMessageRepository.saveAndFlush(chatMessage);

        // 2. 다른 참여자들의 안 읽은 메시지 수 증가
        List<ChatRoomMember> members = chatRoomMemberRepository.findByChatRoomChatRoomId(room.getChatRoomId());
        for (ChatRoomMember member : members) {
            if (member.getMember().getMemberId() != sender.getMemberId()) {
                member.incrementUnreadCount();
                chatRoomMemberRepository.save(member);
            }
        }

        // DTO 시간 정보 업데이트 (null 체크 추가)
        if (chatMessage.getCreatedAt() != null) {
            messageDto.setCreatedAt(chatMessage.getCreatedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        } else {
            messageDto.setCreatedAt(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }
        messageDto.setSenderName(sender.getName());

        // 3. Redis Topic 발행
        ChannelTopic topic = topics.get(room.getChatRoomId());
        if (topic == null) {
            topic = new ChannelTopic("room_" + room.getChatRoomId());
            redisMessageListener.addMessageListener(redisSubscriber, topic);
            topics.put(room.getChatRoomId(), topic);
        }
        redisPublisher.publish(topic, messageDto);
    }
    
    // 채팅방 입장 시 토픽 설정
    public void enterChatRoom(Long roomId) {
        ChannelTopic topic = topics.get(roomId);
        if (topic == null) {
            topic = new ChannelTopic("room_" + roomId);
            redisMessageListener.addMessageListener(redisSubscriber, topic);
            topics.put(roomId, topic);
        }
    }
}
