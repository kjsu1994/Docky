package community.streaming;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.streaming.dto.StreamingVideoDto;
import community.streaming.entity.StreamingVideo;
import community.streaming.repository.StreamingVideoRepository;
import community.streaming.service.StreamingProcessingService;
import community.streaming.service.StreamingStorageService;
import community.streaming.service.StreamingVideoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class StreamingVideoServiceCacheTest {

    @Mock
    private StreamingVideoRepository streamingVideoRepository;

    @Mock
    private MemberService memberService;

    @Mock
    private StreamingStorageService streamingStorageService;

    @Mock
    private StreamingProcessingService streamingProcessingService;

    @Mock
    private AmazonS3Client amazonS3Client;

    @Mock
    private AmazonS3Client publicPresignS3Client;

    @Test
    void readyVideosUseShortCache() {
        StreamingVideo video = readyVideo(1L);
        StreamingVideoService service = service();
        when(streamingVideoRepository.findByStatusOrderByCreatedAtDescVideoIdDesc(any(StreamingVideo.Status.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(video), PageRequest.of(0, 24), 1));

        StreamingVideoDto.ListResponse first = service.getReadyVideos();
        StreamingVideoDto.ListResponse second = service.getReadyVideos();

        assertThat(first.getItems()).hasSize(1);
        assertThat(first.getTotalElements()).isEqualTo(1);
        assertThat(first.getTotalPages()).isEqualTo(1);
        assertThat(second.getItems()).hasSize(1);
        verify(streamingVideoRepository, times(1)).findByStatusOrderByCreatedAtDescVideoIdDesc(any(StreamingVideo.Status.class), any(Pageable.class));
    }

    @Test
    void readyVideoCacheEvictsOldestKeyWhenPageKeysGrow() {
        StreamingVideo video = readyVideo(4L);
        StreamingVideoService service = service();
        when(streamingVideoRepository.findByStatusOrderByCreatedAtDescVideoIdDesc(any(StreamingVideo.Status.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(video), PageRequest.of(0, 24), 2_000));

        for (int page = 1; page <= 65; page++) {
            service.getReadyVideos(page, 24);
        }
        service.getReadyVideos(65, 24);
        verify(streamingVideoRepository, times(65))
                .findByStatusOrderByCreatedAtDescVideoIdDesc(any(StreamingVideo.Status.class), any(Pageable.class));

        service.getReadyVideos(1, 24);

        verify(streamingVideoRepository, times(66))
                .findByStatusOrderByCreatedAtDescVideoIdDesc(any(StreamingVideo.Status.class), any(Pageable.class));
    }

    @Test
    void adminVideosUseBoundedPageQuery() {
        StreamingVideo video = readyVideo(3L);
        StreamingVideoService service = service();
        when(streamingVideoRepository.findAllByOrderByCreatedAtDescVideoIdDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(video), PageRequest.of(0, 100), 125));

        StreamingVideoDto.ListResponse response = service.getAdminVideos(0, 500);

        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(100);
        assertThat(response.getTotalElements()).isEqualTo(125);
        assertThat(response.getTotalPages()).isEqualTo(2);
        verify(streamingVideoRepository).findAllByOrderByCreatedAtDescVideoIdDesc(PageRequest.of(0, 100));
    }

    @Test
    void inboxListUsesBoundedStorageScan() {
        StreamingVideoService service = service();
        when(streamingStorageService.scanInboxFiles(anyInt())).thenReturn(List.of());

        StreamingVideoDto.InboxListResponse response = service.getInboxFiles();

        assertThat(response.getItems()).isEmpty();
        verify(streamingStorageService).scanInboxFiles(100);
    }

    @Test
    void batchUploadRejectsMoreThanExecutorWindow() {
        StreamingVideoService service = service();
        List<MultipartFile> files = IntStream.range(0, 9)
                .mapToObj(index -> new MockMultipartFile(
                        "files",
                        "video-" + index + ".mp4",
                        "video/mp4",
                        "video".getBytes()
                ))
                .collect(Collectors.toList());

        assertThatThrownBy(() -> service.createVideos(null, null, files))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("한 번에 최대 8개 영상만 등록할 수 있습니다.");
        verify(memberService, never()).loginMemberFindByToken();
    }

    @Test
    void uploadRejectsOversizedTitleBeforeStorageWrite() {
        StreamingVideoService service = service();
        Member admin = new Member();
        admin.setEmail("stream-admin@test.com");
        MockMultipartFile file = new MockMultipartFile("file", "video.mp4", "video/mp4", "video".getBytes());
        when(memberService.loginMemberFindByToken()).thenReturn(admin);

        assertThatThrownBy(() -> service.createVideo("a".repeat(201), null, file))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("video title exceeds 200 characters.");
        verify(streamingStorageService, never()).saveSourceFile(any(), any(), any());
        verify(streamingVideoRepository, never()).save(any());
    }

    @Test
    void directUploadCreatesPresignedPutTicket() throws Exception {
        StreamingVideoService service = service();
        StreamingVideoDto.DirectUploadRequest request = new StreamingVideoDto.DirectUploadRequest();
        request.setFileName("movie.mp4");
        request.setContentType("video/mp4");
        request.setFileSize(1024L);
        when(streamingStorageService.detectExtension("movie.mp4")).thenReturn("mp4");
        when(publicPresignS3Client.generatePresignedUrl(any(GeneratePresignedUrlRequest.class)))
                .thenReturn(new URL("https://docky.co.kr/upload-files/streaming/direct/movie.mp4?signature=test"));

        StreamingVideoDto.DirectUploadResponse response = service.createDirectUpload(request);

        assertThat(response.getMethod()).isEqualTo("PUT");
        assertThat(response.getUploadUrl()).startsWith("https://docky.co.kr/upload-files/");
        assertThat(response.getObjectKey()).startsWith("streaming/direct/");
        assertThat(response.getObjectKey()).endsWith(".mp4");
        assertThat(response.getMaxBytes()).isEqualTo(new StreamingProperties().getUpload().getMaxBytes());
        verify(publicPresignS3Client).generatePresignedUrl(any(GeneratePresignedUrlRequest.class));
    }

    @Test
    void directUploadCompleteCopiesObjectAndQueuesProcessing() {
        StreamingVideoService service = service();
        Member admin = new Member();
        admin.setEmail("stream-admin@test.com");
        admin.setName("stream-admin");
        Path root = Path.of(System.getProperty("java.io.tmpdir"), "streaming-direct-unit-test").toAbsolutePath();
        Path rawPath = root.resolve("raw").resolve("77").resolve("source.mp4");
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(4L);
        metadata.setContentType("video/mp4");
        S3Object object = new S3Object();
        object.setObjectContent(new ByteArrayInputStream("data".getBytes()));
        StreamingVideoDto.DirectUploadCompleteRequest request = new StreamingVideoDto.DirectUploadCompleteRequest();
        request.setObjectKey("streaming/direct/uploaded.mp4");
        request.setFileName("uploaded.mp4");
        request.setTitle("Uploaded");
        request.setContentType("video/mp4");
        request.setFileSize(4L);

        when(streamingStorageService.detectExtension("uploaded.mp4")).thenReturn("mp4");
        when(amazonS3Client.doesObjectExist("upload-files", "streaming/direct/uploaded.mp4")).thenReturn(true);
        when(amazonS3Client.getObjectMetadata("upload-files", "streaming/direct/uploaded.mp4")).thenReturn(metadata);
        when(amazonS3Client.getObject("upload-files", "streaming/direct/uploaded.mp4")).thenReturn(object);
        when(memberService.loginMemberFindByToken()).thenReturn(admin);
        when(streamingStorageService.resolveRoot()).thenReturn(root);
        when(streamingStorageService.saveSourceStream(eq(77L), eq("mp4"), any(InputStream.class))).thenReturn(rawPath);
        when(streamingVideoRepository.save(any(StreamingVideo.class))).thenAnswer(invocation -> {
            StreamingVideo video = invocation.getArgument(0);
            if (video.getVideoId() == null) {
                video.setVideoId(77L);
            }
            return video;
        });

        StreamingVideoDto.Response response = service.completeDirectUpload(request);

        assertThat(response.getVideoId()).isEqualTo(77L);
        assertThat(response.getStatus()).isEqualTo("PROCESSING");
        verify(streamingStorageService).saveSourceStream(eq(77L), eq("mp4"), any(InputStream.class));
        verify(streamingProcessingService).processVideoAsync(77L);
        verify(amazonS3Client).deleteObject("upload-files", "streaming/direct/uploaded.mp4");
    }

    @Test
    void inboxImportRejectsMoreThanExecutorWindow() {
        StreamingVideoService service = service();
        List<String> fileNames = IntStream.range(0, 9)
                .mapToObj(index -> "video-" + index + ".mp4")
                .collect(Collectors.toList());

        assertThatThrownBy(() -> service.importInboxFiles(fileNames, null))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("한 번에 최대 8개 영상만 등록할 수 있습니다.");
        verify(memberService, never()).loginMemberFindByToken();
        verify(streamingStorageService, never()).scanInboxFiles(anyInt());
    }

    @Test
    void inboxImportUsesSingleFileMetadataLookup() {
        StreamingVideoService service = service();
        Member admin = new Member();
        admin.setEmail("stream-admin@test.com");
        admin.setName("stream-admin");
        Path root = Path.of(System.getProperty("java.io.tmpdir"), "streaming-unit-test").toAbsolutePath();
        Path inboxPath = root.resolve("inbox").resolve("import.mp4");
        Path rawPath = root.resolve("raw").resolve("77").resolve("source.mp4");
        StreamingStorageService.InboxFileItem inboxFile = new StreamingStorageService.InboxFileItem(
                "import.mp4",
                "import",
                "mp4",
                128L,
                LocalDateTime.now().minusMinutes(1),
                true,
                null
        );

        when(memberService.loginMemberFindByToken()).thenReturn(admin);
        when(streamingStorageService.getInboxFileItem("import.mp4")).thenReturn(inboxFile);
        when(streamingStorageService.resolveInboxFile("import.mp4")).thenReturn(inboxPath);
        when(streamingStorageService.resolveRoot()).thenReturn(root);
        when(streamingStorageService.moveInboxFileToRaw(eq(77L), eq("mp4"), eq(inboxPath))).thenReturn(rawPath);
        when(streamingVideoRepository.save(any(StreamingVideo.class))).thenAnswer(invocation -> {
            StreamingVideo video = invocation.getArgument(0);
            if (video.getVideoId() == null) {
                video.setVideoId(77L);
            }
            return video;
        });

        StreamingVideoDto.ListResponse response = service.importInboxFiles(List.of(" import.mp4 ", "import.mp4"), null);

        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getVideoId()).isEqualTo(77L);
        verify(streamingStorageService).getInboxFileItem("import.mp4");
        verify(streamingStorageService, never()).scanInboxFiles(anyInt());
        verify(streamingProcessingService).processVideoAsync(77L);
    }

    @Test
    void deleteVideoClearsReadyVideoCache() {
        StreamingVideo video = readyVideo(2L);
        StreamingVideoService service = service();
        when(streamingVideoRepository.findByStatusOrderByCreatedAtDescVideoIdDesc(any(StreamingVideo.Status.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(video), PageRequest.of(0, 24), 1));
        when(streamingVideoRepository.findById(2L)).thenReturn(Optional.of(video));

        service.getReadyVideos();
        service.deleteVideo(2L);
        service.getReadyVideos();

        verify(streamingVideoRepository, times(2)).findByStatusOrderByCreatedAtDescVideoIdDesc(any(StreamingVideo.Status.class), any(Pageable.class));
        verify(streamingStorageService).deleteVideoFiles(2L);
        verify(streamingVideoRepository).delete(video);
    }

    private StreamingVideoService service() {
        StreamingVideoService service = new StreamingVideoService(
                streamingVideoRepository,
                memberService,
                streamingStorageService,
                streamingProcessingService,
                amazonS3Client,
                publicPresignS3Client,
                new StreamingProperties()
        );
        ReflectionTestUtils.setField(service, "s3Bucket", "upload-files");
        return service;
    }

    private StreamingVideo readyVideo(Long id) {
        StreamingVideo video = new StreamingVideo();
        video.setVideoId(id);
        video.setTitle("캐시 테스트 영상");
        video.setDescription("ready");
        video.setStatus(StreamingVideo.Status.READY);
        video.setSourceExtension("mp4");
        video.setContentType("video/mp4");
        video.setFileSize(128L);
        video.markReady("hls/" + id + "/index.m3u8", "thumb/" + id + "/thumbnail.jpg", 90L);
        return video;
    }
}
