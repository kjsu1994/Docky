package community.chat.entity;

import community.config.AuditingFields;
import community.member.entity.Member;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.persistence.*;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "chat_messages",
        indexes = {
                @Index(
                        name = "idx_chat_msg_room_created_id",
                        columnList = "chat_room_id, createdAt, messageId"
                )
        }
)
public class ChatMessage extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long messageId;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false)
    private MessageType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_room_id")
    private ChatRoom chatRoom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    private Member sender;

    @Lob
    @Column(name = "content", nullable = false, columnDefinition = "CLOB")
    private String message;

    @Column(name = "attachment_url", length = 1000)
    private String attachmentUrl;

    @Column(name = "attachment_name", length = 255)
    private String attachmentName;

    @Column(name = "attachment_content_type", length = 255)
    private String attachmentContentType;

    @Column(name = "attachment_size")
    private Long attachmentSize;

    @Builder
    public ChatMessage(MessageType type,
                       ChatRoom chatRoom,
                       Member sender,
                       String message,
                       String attachmentUrl,
                       String attachmentName,
                       String attachmentContentType,
                       Long attachmentSize) {
        this.type = type;
        this.chatRoom = chatRoom;
        this.sender = sender;
        this.message = message;
        this.attachmentUrl = attachmentUrl;
        this.attachmentName = attachmentName;
        this.attachmentContentType = attachmentContentType;
        this.attachmentSize = attachmentSize;
    }

    public enum MessageType {
        ENTER, TALK, LEAVE, FILE
    }
}
