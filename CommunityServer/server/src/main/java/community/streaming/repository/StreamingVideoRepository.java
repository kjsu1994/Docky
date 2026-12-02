package community.streaming.repository;

import community.streaming.entity.StreamingVideo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StreamingVideoRepository extends JpaRepository<StreamingVideo, Long> {
    Page<StreamingVideo> findAllByOrderByCreatedAtDescVideoIdDesc(Pageable pageable);
    Page<StreamingVideo> findByStatusOrderByCreatedAtDescVideoIdDesc(StreamingVideo.Status status, Pageable pageable);
}
