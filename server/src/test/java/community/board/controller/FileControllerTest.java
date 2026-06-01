package community.board.controller;

import com.amazonaws.services.s3.AmazonS3Client;
import community.board.entity.Board;
import community.board.entity.UploadFile;
import community.board.repository.UploadFileRepository;
import community.exception.BusinessLogicException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FileControllerTest {

    @Test
    void downloadFileRejectsHiddenBoardAttachmentBeforeS3Lookup() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        FileController controller = new FileController(amazonS3Client, uploadFileRepository);
        ReflectionTestUtils.setField(controller, "s3Bucket", "upload-files");

        Board hiddenBoard = new Board();
        hiddenBoard.setBoardId(10L);
        hiddenBoard.setHiddenYn(true);

        UploadFile uploadFile = new UploadFile();
        uploadFile.setFileId(1L);
        uploadFile.setFileName("boards/10/file.txt");
        uploadFile.setBoard(hiddenBoard);
        when(uploadFileRepository.findByFileId(1L)).thenReturn(Optional.of(uploadFile));

        assertThatThrownBy(() -> controller.downloadFile(1L))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("첨부파일을 찾을 수 없습니다.");
        verify(amazonS3Client, never()).getObject("upload-files", "boards/10/file.txt");
    }
}
