package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.PutObjectRequest;
import community.board.entity.Board;
import community.board.entity.UploadFile;
import community.board.repository.BoardRepository;
import community.board.repository.UploadFileRepository;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class S3ServiceBoardAttachmentTest {

    @Test
    void boardAttachmentUploadStoresUniqueObjectKeysForSameOriginalFileName() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        UploadFileRepository uploadFileRepository = mock(UploadFileRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        S3Service s3Service = new S3Service(
                amazonS3Client,
                uploadFileRepository,
                boardRepository,
                mock(MemberService.class)
        );
        ReflectionTestUtils.setField(s3Service, "S3Bucket", "upload-files");

        Board board = new Board();
        board.setBoardId(10L);
        List<UploadFile> savedFiles = new ArrayList<>();

        when(uploadFileRepository.save(any(UploadFile.class))).thenAnswer(invocation -> {
            UploadFile uploadFile = invocation.getArgument(0);
            savedFiles.add(uploadFile);
            return uploadFile;
        });
        when(uploadFileRepository.countByBoardBoardId(10L)).thenReturn(0L);
        when(uploadFileRepository.findByBoardBoardIdOrderByFileIdAsc(10L)).thenAnswer(invocation -> List.copyOf(savedFiles));
        when(boardRepository.findById(10L)).thenReturn(Optional.of(board));
        when(boardRepository.save(board)).thenReturn(board);
        when(amazonS3Client.getUrl(eq("upload-files"), anyString())).thenAnswer(invocation ->
                new URL("https://cdn.example.com/" + invocation.getArgument(1, String.class)));

        MockMultipartFile first = new MockMultipartFile("files", "same.png", "image/png", new byte[]{1});
        MockMultipartFile second = new MockMultipartFile("files", "same.png", "image/png", new byte[]{2});

        s3Service.uploadFiles(new MultipartFile[]{first, second}, board);

        List<String> storedKeys = savedFiles.stream()
                .map(UploadFile::getFileName)
                .collect(Collectors.toList());
        assertThat(storedKeys).hasSize(2).doesNotHaveDuplicates();
        assertThat(storedKeys).allSatisfy(key -> {
            assertThat(key).startsWith("boards/10/");
            assertThat(key).endsWith("/same.png");
            assertThat(key).isNotEqualTo("same.png");
        });

        ArgumentCaptor<PutObjectRequest> putObjectCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(amazonS3Client, times(2)).putObject(putObjectCaptor.capture());
        assertThat(putObjectCaptor.getAllValues())
                .extracting(PutObjectRequest::getKey)
                .containsExactlyElementsOf(storedKeys);
        assertThat(putObjectCaptor.getAllValues())
                .extracting(PutObjectRequest::getCannedAcl)
                .containsOnlyNulls();
        assertThat(board.getDelegateImagePath()).isEqualTo("https://cdn.example.com/" + storedKeys.get(1));
    }
}
