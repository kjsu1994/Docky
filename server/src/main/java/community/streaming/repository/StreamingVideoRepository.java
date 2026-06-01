package community.streaming.repository;

import community.member.entity.Member;
import community.streaming.entity.StreamingVideo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StreamingVideoRepository extends JpaRepository<StreamingVideo, Long> {
    Page<StreamingVideo> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<StreamingVideo> findByStatusOrderByCreatedAtDesc(StreamingVideo.Status status, Pageable pageable);
    List<StreamingVideo> findByCreatedByOrderByCreatedAtDesc(Member createdBy);
}
