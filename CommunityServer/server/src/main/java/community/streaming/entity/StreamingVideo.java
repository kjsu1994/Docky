package community.streaming.entity;

import community.config.AuditingFields;
import community.member.entity.Member;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.JoinColumn;
import javax.persistence.Lob;
import javax.persistence.ManyToOne;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "streaming_video", indexes = {
        @Index(name = "idx_streaming_video_created_id", columnList = "createdAt, video_id"),
        @Index(name = "idx_streaming_video_status_created_id", columnList = "status, createdAt, video_id")
})
@SequenceGenerator(
        name = "streaming_video_seq_gen",
        sequenceName = "STREAMING_VIDEO_SEQ",
        allocationSize = 1
)
public class StreamingVideo extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "streaming_video_seq_gen")
    @Column(name = "video_id")
    private Long videoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private Member createdBy;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.UPLOADING;

    @Column(name = "source_path", nullable = false, length = 1000)
    private String sourcePath;

    @Column(name = "playlist_path", length = 1000)
    private String playlistPath;

    @Column(name = "thumbnail_path", length = 1000)
    private String thumbnailPath;

    @Column(name = "source_extension", nullable = false, length = 20)
    private String sourceExtension;

    @Column(name = "content_type", length = 255)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "duration_seconds")
    private Long durationSeconds;

    @Lob
    @Column(name = "failure_reason")
    private String failureReason;

    public enum Status {
        UPLOADING,
        PROCESSING,
        READY,
        FAILED
    }

    public void markProcessing() {
        this.status = Status.PROCESSING;
        this.failureReason = null;
    }

    public void markReady(String playlistPath, String thumbnailPath, Long durationSeconds) {
        this.status = Status.READY;
        this.playlistPath = playlistPath;
        this.thumbnailPath = thumbnailPath;
        this.durationSeconds = durationSeconds;
        this.failureReason = null;
    }

    public void markFailed(String failureReason) {
        this.status = Status.FAILED;
        this.failureReason = failureReason;
    }
}
