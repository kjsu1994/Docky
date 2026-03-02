package community.streaming.repository;

import community.member.entity.Member;
import community.streaming.entity.StreamingVideo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StreamingVideoRepository extends JpaRepository<StreamingVideo, Long> {
    List<StreamingVideo> findAllByOrderByCreatedAtDesc();
    List<StreamingVideo> findByStatusOrderByCreatedAtDesc(StreamingVideo.Status status);
    List<StreamingVideo> findByCreatedByOrderByCreatedAtDesc(Member createdBy);
}
