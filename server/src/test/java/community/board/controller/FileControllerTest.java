package community.board.controller;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import community.board.entity.Board;
import community.board.entity.UploadFile;
import community.board.repository.UploadFileRepository;
import community.board.service.S3Service;
import community.exception.BusinessLogicException;
import community.exception.ExceptionController;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import java.io.ByteArrayInputStream;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FileControllerTest {

    @Test
    void downloadFileRejectsNonPositiveFileIdBeforeRepositoryLookup() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        FileController controller = new FileController(amazonS3Client, uploadFileRepository);
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(methodValidatedController(controller))
                .setControllerAdvice(new ExceptionController())
                .build();

        mockMvc.perform(get("/file/0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(uploadFileRepository, amazonS3Client);
    }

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

    @Test
    void downloadFileRejectsAttachmentOutsideBoardObjectPrefixBeforeS3Lookup() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        FileController controller = new FileController(amazonS3Client, uploadFileRepository);
        ReflectionTestUtils.setField(controller, "s3Bucket", "upload-files");

        Board board = new Board();
        board.setBoardId(10L);

        UploadFile uploadFile = new UploadFile();
        uploadFile.setFileId(2L);
        uploadFile.setFileName("chat/private.png");
        uploadFile.setBoard(board);
        when(uploadFileRepository.findByFileId(2L)).thenReturn(Optional.of(uploadFile));

        assertThatThrownBy(() -> controller.downloadFile(2L))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("첨부파일을 찾을 수 없습니다.");
        verify(amazonS3Client, never()).getObject("upload-files", "chat/private.png");
    }

    @Test
    void downloadFileRejectsMismatchedBoardObjectPrefixBeforeS3Lookup() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        FileController controller = new FileController(amazonS3Client, uploadFileRepository);
        ReflectionTestUtils.setField(controller, "s3Bucket", "upload-files");

        Board board = new Board();
        board.setBoardId(10L);

        UploadFile uploadFile = new UploadFile();
        uploadFile.setFileId(3L);
        uploadFile.setFileName("boards/11/file.txt");
        uploadFile.setBoard(board);
        when(uploadFileRepository.findByFileId(3L)).thenReturn(Optional.of(uploadFile));

        assertThatThrownBy(() -> controller.downloadFile(3L))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("첨부파일을 찾을 수 없습니다.");
        verify(amazonS3Client, never()).getObject("upload-files", "boards/11/file.txt");
    }

    @Test
    void downloadFileReturnsAttachmentWithNosniffAndSafeContentType() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        FileController controller = new FileController(amazonS3Client, uploadFileRepository);
        ReflectionTestUtils.setField(controller, "s3Bucket", "upload-files");

        Board board = new Board();
        board.setBoardId(10L);

        UploadFile uploadFile = new UploadFile();
        uploadFile.setFileId(4L);
        uploadFile.setFileName("boards/10/uuid/report.pdf");
        uploadFile.setBoard(board);
        when(uploadFileRepository.findByFileId(4L)).thenReturn(Optional.of(uploadFile));

        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("not a media type");
        metadata.setContentLength(3L);
        s3Object.setObjectMetadata(metadata);
        s3Object.setObjectContent(new ByteArrayInputStream(new byte[]{1, 2, 3}));
        when(amazonS3Client.getObject("upload-files", "boards/10/uuid/report.pdf")).thenReturn(s3Object);

        ResponseEntity<InputStreamResource> response = controller.downloadFile(4L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .isEqualTo("attachment; filename*=UTF-8''report.pdf");
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_OCTET_STREAM);
    }

    @Test
    void downloadFileRejectsOversizedStoredAttachmentBeforeStreamingBody() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        FileController controller = new FileController(amazonS3Client, uploadFileRepository);
        ReflectionTestUtils.setField(controller, "s3Bucket", "upload-files");

        Board board = new Board();
        board.setBoardId(10L);

        UploadFile uploadFile = new UploadFile();
        uploadFile.setFileId(5L);
        uploadFile.setFileName("boards/10/uuid/large.bin");
        uploadFile.setBoard(board);
        when(uploadFileRepository.findByFileId(5L)).thenReturn(Optional.of(uploadFile));

        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(S3Service.BOARD_ATTACHMENT_MAX_SIZE + 1);
        s3Object.setObjectMetadata(metadata);
        when(amazonS3Client.getObject("upload-files", "boards/10/uuid/large.bin")).thenReturn(s3Object);

        ResponseEntity<InputStreamResource> response = controller.downloadFile(5L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(response.getBody()).isNull();
    }

    private Object methodValidatedController(FileController controller) {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        MethodValidationPostProcessor processor = new MethodValidationPostProcessor();
        processor.setValidator(validator);
        processor.setProxyTargetClass(true);
        processor.afterPropertiesSet();
        return processor.postProcessAfterInitialization(controller, "fileController");
    }
}
