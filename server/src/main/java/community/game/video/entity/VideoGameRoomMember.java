package community.game.video.entity;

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
        name = "VIDEO_GAME_ROOM_MEMBER_TB",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "UK_VG_ROOM_MEMBER",
                        columnNames = {"VIDEO_GAME_ROOM_ID", "MEMBER_ID"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_vg_room_member_room_seat",
                        columnList = "VIDEO_GAME_ROOM_ID, SEAT_NO"
                ),
                @Index(
                        name = "idx_vg_room_member_member_modified",
                        columnList = "MEMBER_ID, modifiedAt, VIDEO_GAME_ROOM_MEMBER_ID"
                )
        }
)
public class VideoGameRoomMember extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "video_game_room_member_seq_gen")
    @SequenceGenerator(
            name = "video_game_room_member_seq_gen",
            sequenceName = "VIDEO_GAME_ROOM_MEMBER_SEQ",
            allocationSize = 1
    )
    @Column(name = "VIDEO_GAME_ROOM_MEMBER_ID")
    private Long videoGameRoomMemberId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "VIDEO_GAME_ROOM_ID", nullable = false)
    private VideoGameRoom room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "MEMBER_ID", nullable = false)
    private Member member;

    @Column(name = "SEAT_NO", nullable = false)
    private int seatNo;

    @Column(name = "READY_FLAG", nullable = false)
    private boolean ready;

    @Builder
    public VideoGameRoomMember(VideoGameRoom room, Member member, int seatNo, boolean ready) {
        this.room = room;
        this.member = member;
        this.seatNo = seatNo;
        this.ready = ready;
    }

    public void setReady(boolean ready) {
        this.ready = ready;
    }

    public void changeSeatNo(int seatNo) {
        this.seatNo = seatNo;
    }
}
