package community.game.nothanks.entity;

import community.config.AuditingFields;
import community.member.entity.Member;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "NO_THANKS_ROOM_MEMBER_TB",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "UK_NT_ROOM_MEMBER",
                        columnNames = {"NO_THANKS_ROOM_ID", "MEMBER_ID"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_nt_room_member_room_seat",
                        columnList = "NO_THANKS_ROOM_ID, SEAT_NO"
                ),
                @Index(
                        name = "idx_nt_room_member_member_modified",
                        columnList = "MEMBER_ID, modifiedAt, NO_THANKS_ROOM_MEMBER_ID"
                )
        }
)
public class NoThanksRoomMember extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "no_thanks_room_member_seq_gen")
    @SequenceGenerator(
            name = "no_thanks_room_member_seq_gen",
            sequenceName = "NO_THANKS_ROOM_MEMBER_SEQ",
            allocationSize = 1
    )
    @Column(name = "NO_THANKS_ROOM_MEMBER_ID")
    private Long noThanksRoomMemberId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "NO_THANKS_ROOM_ID", nullable = false)
    private NoThanksRoom room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "MEMBER_ID", nullable = false)
    private Member member;

    @Column(name = "SEAT_NO", nullable = false)
    private int seatNo;

    @Column(name = "READY_FLAG", nullable = false)
    private boolean ready;

    @Builder
    public NoThanksRoomMember(NoThanksRoom room, Member member, int seatNo, boolean ready) {
        this.room = room;
        this.member = member;
        this.seatNo = seatNo;
        this.ready = ready;
    }

    public void setReady(boolean ready) {
        this.ready = ready;
    }
}
