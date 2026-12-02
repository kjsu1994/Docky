package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.board.repository.UploadFileRepository;
import community.exception.BusinessLogicException;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class S3ServiceBoardAttachmentLimitTest {

    @Test
    void boardAttachmentUploadRejectsMoreThanFiveFilesPerBoard() throws Exception {
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client, uploadFileRepository);
        Board board = board(10L);
        when(uploadFileRepository.countByBoardBoardId(10L)).thenReturn(0L);

        MultipartFile[] files = new MultipartFile[]{
                file("1.txt", 1),
                file("2.txt", 1),
                file("3.txt", 1),
                file("4.txt", 1),
                file("5.txt", 1),
                file("6.txt", 1),
        };

        assertThatThrownBy(() -> s3Service.uploadFiles(files, board))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("게시글 첨부파일은 최대 5개까지 업로드할 수 있습니다.");
        verify(amazonS3Client, never()).putObject(any());
    }

    @Test
    void boardAttachmentUploadRejectsFilesOverTwentyMegabytes() throws Exception {
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client, uploadFileRepository);
        Board board = board(10L);
        when(uploadFileRepository.countByBoardBoardId(10L)).thenReturn(0L);

        MultipartFile[] files = new MultipartFile[]{
                file("large.bin", S3Service.BOARD_ATTACHMENT_MAX_SIZE + 1),
        };

        assertThatThrownBy(() -> s3Service.uploadFiles(files, board))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("게시글 첨부파일은 파일당 20MB 이하만 업로드할 수 있습니다.");
        verify(amazonS3Client, never()).putObject(any());
    }

    @Test
    void countBoardAttachmentsUsesCountQueryWithoutLoadingFileEntities() {
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        S3Service s3Service = service(mock(AmazonS3Client.class), uploadFileRepository);
        when(uploadFileRepository.countByBoardBoardId(10L)).thenReturn(4L);

        int count = s3Service.countBoardAttachments(10L);

        assertThat(count).isEqualTo(4);
        verify(uploadFileRepository, never()).findByBoardBoardIdOrderByFileIdAsc(10L);
    }

    private S3Service service(AmazonS3Client amazonS3Client, UploadFileRepository uploadFileRepository) {
        S3Service s3Service = new S3Service(
                amazonS3Client,
                uploadFileRepository,
                mock(BoardRepository.class),
                mock(MemberService.class)
        );
        ReflectionTestUtils.setField(s3Service, "S3Bucket", "upload-files");
        return s3Service;
    }

    private Board board(Long boardId) {
        Board board = new Board();
        board.setBoardId(boardId);
        return board;
    }

    private MockMultipartFile file(String name, long size) throws IOException {
        return new MockMultipartFile("files", name, "application/octet-stream", new SizedInputStream(size));
    }

    private static class SizedInputStream extends java.io.InputStream {
        private long remaining;

        private SizedInputStream(long size) {
            this.remaining = size;
        }

        @Override
        public int read() {
            if (remaining <= 0) {
                return -1;
            }
            remaining -= 1;
            return 0;
        }
    }
}
