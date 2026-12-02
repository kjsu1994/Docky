package community.board.repository;

import community.board.entity.UploadFile;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UploadFileRepository extends JpaRepository<UploadFile, Long> {
    List<UploadFile> findByBoardBoardIdOrderByFileIdAsc(Long boardId);
    long countByBoardBoardId(Long boardId);
    Optional<UploadFile> findByFileIdAndBoardBoardId(Long fileId, Long boardId);

    @EntityGraph(attributePaths = "board")
    Optional<UploadFile> findByFileId(Long fileId);
}
