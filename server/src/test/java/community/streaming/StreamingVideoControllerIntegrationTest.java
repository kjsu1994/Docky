package community.streaming;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.auth.mfa.AdminMfaService;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.streaming.entity.StreamingVideo;
import community.streaming.repository.StreamingVideoRepository;
import community.streaming.service.StreamingProcessingService;
import community.streaming.service.StreamingStorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import javax.servlet.http.HttpServletRequest;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StreamingVideoControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StreamingVideoRepository streamingVideoRepository;

    @Autowired
    private StreamingStorageService streamingStorageService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private StreamingProcessingService streamingProcessingService;

    @MockBean
    private AdminMfaService adminMfaService;

    @BeforeEach
    void allowVerifiedAdminMfaSession() {
        when(adminMfaService.isAdmin(any(Member.class))).thenAnswer(invocation -> {
            Member member = invocation.getArgument(0);
            return member != null
                    && member.getRoles() != null
                    && member.getRoles().stream().anyMatch(role -> "ROLE_ADMIN".equals(role) || "ROLE_MASTER".equals(role));
        });
        when(adminMfaService.isVerified(any(HttpServletRequest.class))).thenReturn(true);
    }

    @AfterEach
    void tearDown() throws Exception {
        streamingVideoRepository.deleteAll();
        memberRepository.deleteAll();
        Path root = streamingStorageService.resolveRoot();
        if (Files.exists(root)) {
            Files.walk(root)
                    .sorted(java.util.Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (Exception ignored) {
                        }
                    });
        }
    }

    @Test
    @DisplayName("admin can upload a streaming source and processing is queued")
    void adminCanUploadStreamingVideo() throws Exception {
        String adminEmail = uniqueEmail("stream-admin");
        createMember(adminEmail, "ROLE_ADMIN");

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "sample.mp4",
                "video/mp4",
                "fake-video-data".getBytes(StandardCharsets.UTF_8)
        );

        String response = mockMvc.perform(multipart("/admin/streaming/videos")
                        .file(file)
                        .param("title", "Admin upload")
                        .param("description", "processing video")
                        .with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Admin upload"))
                .andExpect(jsonPath("$.data.status").value("PROCESSING"))
                .andExpect(jsonPath("$.data.source_extension").value("mp4"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        long videoId = objectMapper.readTree(response).path("data").path("video_id").asLong();
        verify(streamingProcessingService).processVideoAsync(videoId);

        StreamingVideo saved = streamingVideoRepository.findById(videoId).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(saved.getSourcePath()).contains("raw/" + videoId + "/source.mp4");
    }

    @Test
    @DisplayName("admin can upload multiple streaming sources in a single request")
    void adminCanUploadStreamingVideosInBatch() throws Exception {
        String adminEmail = uniqueEmail("stream-batch-admin");
        createMember(adminEmail, "ROLE_ADMIN");

        MockMultipartFile firstFile = new MockMultipartFile(
                "files",
                "alpha.mp4",
                "video/mp4",
                "fake-video-data-1".getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile secondFile = new MockMultipartFile(
                "files",
                "beta.webm",
                "video/webm",
                "fake-video-data-2".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/admin/streaming/videos/batch")
                        .file(firstFile)
                        .file(secondFile)
                        .param("description", "batch upload")
                        .with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].title").value("alpha"))
                .andExpect(jsonPath("$.data.items[1].title").value("beta"))
                .andExpect(jsonPath("$.data.items[1].source_extension").value("webm"));

        List<StreamingVideo> savedVideos = streamingVideoRepository.findAllByOrderByCreatedAtDescVideoIdDesc(PageRequest.of(0, 10)).getContent();
        org.assertj.core.api.Assertions.assertThat(savedVideos).hasSize(2);
        verify(streamingProcessingService).processVideoAsync(savedVideos.get(0).getVideoId());
        verify(streamingProcessingService).processVideoAsync(savedVideos.get(1).getVideoId());
    }

    @Test
    @DisplayName("streaming lists use video id as a stable tie breaker")
    void streamingListsUseVideoIdTieBreaker() throws Exception {
        String ownerEmail = uniqueEmail("stream-stable-order");
        createMember(ownerEmail, "ROLE_ADMIN");
        StreamingVideo first = createReadyVideo(ownerEmail);
        StreamingVideo second = createReadyVideo(ownerEmail);
        LocalDateTime sameCreatedAt = LocalDateTime.of(2026, 6, 2, 12, 0);
        jdbcTemplate.update(
                "update streaming_video set created_at = ? where video_id in (?, ?)",
                Timestamp.valueOf(sameCreatedAt),
                first.getVideoId(),
                second.getVideoId()
        );

        mockMvc.perform(get("/streaming/videos")
                        .with(user("viewer@test.com").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].video_id").value(second.getVideoId()))
                .andExpect(jsonPath("$.data.items[1].video_id").value(first.getVideoId()));

        mockMvc.perform(get("/admin/streaming/videos")
                        .with(user(ownerEmail).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].video_id").value(second.getVideoId()))
                .andExpect(jsonPath("$.data.items[1].video_id").value(first.getVideoId()));
    }

    @Test
    @DisplayName("ready videos are listed and served for playback")
    void readyVideosAreListedAndServed() throws Exception {
        String ownerEmail = uniqueEmail("stream-owner");
        createMember(ownerEmail, "ROLE_ADMIN");
        createMember(uniqueEmail("stream-user"), "ROLE_USER");

        StreamingVideo readyVideo = createReadyVideo(ownerEmail);

        mockMvc.perform(get("/streaming/videos")
                        .with(user("viewer@test.com").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].video_id").value(readyVideo.getVideoId()))
                .andExpect(jsonPath("$.data.items[0].status").value("READY"));

        mockMvc.perform(get("/streaming/videos/{video-id}/play", readyVideo.getVideoId())
                        .with(user("viewer@test.com").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.playlist_url").value("/api/streaming/videos/" + readyVideo.getVideoId() + "/hls/index.m3u8"));

        mockMvc.perform(get("/streaming/videos/{video-id}/playlist.m3u8", readyVideo.getVideoId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.apple.mpegurl"))
                .andExpect(content().string(startsWith("#EXTM3U")));

        mockMvc.perform(get("/streaming/videos/{video-id}/hls/segment_00000.ts", readyVideo.getVideoId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("video/mp2t"));

        mockMvc.perform(get("/streaming/videos/{video-id}/thumbnail", readyVideo.getVideoId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable"));
    }

    @Test
    @DisplayName("HLS asset endpoint rejects files outside generated segment naming")
    void hlsAssetEndpointRejectsUnexpectedFileNames() throws Exception {
        String ownerEmail = uniqueEmail("stream-hls-boundary");
        createMember(ownerEmail, "ROLE_ADMIN");
        StreamingVideo readyVideo = createReadyVideo(ownerEmail);
        Path playlistDir = streamingStorageService.prepareHlsDirectory(readyVideo.getVideoId());
        Files.write(playlistDir.resolve("debug.txt"), "debug".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(get("/streaming/videos/{video-id}/hls/debug.txt", readyVideo.getVideoId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("HLS asset endpoint serves only regular generated segment files")
    void hlsAssetEndpointRejectsNonRegularSegmentPath() throws Exception {
        String ownerEmail = uniqueEmail("stream-hls-regular-file");
        createMember(ownerEmail, "ROLE_ADMIN");
        StreamingVideo readyVideo = createReadyVideo(ownerEmail);
        Path playlistDir = streamingStorageService.prepareHlsDirectory(readyVideo.getVideoId());
        Files.createDirectory(playlistDir.resolve("segment_00001.ts"));

        mockMvc.perform(get("/streaming/videos/{video-id}/hls/segment_00001.ts", readyVideo.getVideoId()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("streaming asset endpoints require a ready video record")
    void streamingAssetEndpointsRequireReadyVideoRecord() throws Exception {
        String ownerEmail = uniqueEmail("stream-asset-state");
        createMember(ownerEmail, "ROLE_ADMIN");
        StreamingVideo processingVideo = createProcessingVideoWithFiles(ownerEmail);

        mockMvc.perform(get("/streaming/videos/{video-id}/playlist.m3u8", processingVideo.getVideoId()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/streaming/videos/{video-id}/hls/segment_00000.ts", processingVideo.getVideoId()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/streaming/videos/{video-id}/thumbnail", processingVideo.getVideoId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("admin can delete a streaming video and its files")
    void adminCanDeleteStreamingVideo() throws Exception {
        String ownerEmail = uniqueEmail("stream-delete");
        createMember(ownerEmail, "ROLE_ADMIN");
        StreamingVideo readyVideo = createReadyVideo(ownerEmail);

        mockMvc.perform(delete("/admin/streaming/videos/{video-id}", readyVideo.getVideoId())
                        .with(user(ownerEmail).roles("ADMIN")))
                .andExpect(status().isNoContent());

        org.assertj.core.api.Assertions.assertThat(streamingVideoRepository.findById(readyVideo.getVideoId())).isEmpty();
        org.assertj.core.api.Assertions.assertThat(Files.exists(streamingStorageService.resolvePlaylistPath(readyVideo.getVideoId()))).isFalse();
    }

    @Test
    @DisplayName("admin can scan inbox and see ready or blocked files")
    void adminCanScanInboxFiles() throws Exception {
        String adminEmail = uniqueEmail("stream-inbox-scan");
        createMember(adminEmail, "ROLE_ADMIN");

        Path inboxDir = streamingStorageService.resolveInboxDirectory();
        Files.createDirectories(inboxDir);

        Path readyFile = inboxDir.resolve("movie.mp4");
        Files.write(readyFile, "ready-video".getBytes(StandardCharsets.UTF_8));
        Files.setLastModifiedTime(readyFile, FileTime.from(Instant.now().minusSeconds(30)));

        Path unsupportedFile = inboxDir.resolve("legacy.avi");
        Files.write(unsupportedFile, "legacy-video".getBytes(StandardCharsets.UTF_8));
        Files.setLastModifiedTime(unsupportedFile, FileTime.from(Instant.now().minusSeconds(30)));

        Path copyingFile = inboxDir.resolve("copying.webm");
        Files.write(copyingFile, "recent-video".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(get("/admin/streaming/videos/inbox")
                        .with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(3)))
                .andExpect(jsonPath("$.data.items[?(@.file_name=='movie.mp4')].ready").value(org.hamcrest.Matchers.contains(true)))
                .andExpect(jsonPath("$.data.items[?(@.file_name=='legacy.avi')].ready").value(org.hamcrest.Matchers.contains(false)))
                .andExpect(jsonPath("$.data.items[?(@.file_name=='copying.webm')].ready").value(org.hamcrest.Matchers.contains(false)));
    }

    @Test
    @DisplayName("admin inbox scan returns only the latest 100 files")
    void adminInboxScanIsLimitedToLatestFiles() throws Exception {
        String adminEmail = uniqueEmail("stream-inbox-limit");
        createMember(adminEmail, "ROLE_ADMIN");

        Path inboxDir = streamingStorageService.resolveInboxDirectory();
        Files.createDirectories(inboxDir);

        Instant baseTime = Instant.now().minusSeconds(300);
        for (int index = 0; index < 105; index++) {
            String fileName = String.format("video-%03d.mp4", index);
            Path file = inboxDir.resolve(fileName);
            Files.write(file, ("video-" + index).getBytes(StandardCharsets.UTF_8));
            Files.setLastModifiedTime(file, FileTime.from(baseTime.plusSeconds(index)));
        }

        mockMvc.perform(get("/admin/streaming/videos/inbox")
                        .with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(100)))
                .andExpect(jsonPath("$.data.items[0].file_name").value("video-104.mp4"))
                .andExpect(jsonPath("$.data.items[99].file_name").value("video-005.mp4"))
                .andExpect(jsonPath("$.data.items[?(@.file_name=='video-004.mp4')]", hasSize(0)));
    }

    @Test
    @DisplayName("admin can import ready inbox files and queue processing")
    void adminCanImportInboxFiles() throws Exception {
        String adminEmail = uniqueEmail("stream-inbox-import");
        createMember(adminEmail, "ROLE_ADMIN");

        Path inboxDir = streamingStorageService.resolveInboxDirectory();
        Files.createDirectories(inboxDir);

        Path inboxFile = inboxDir.resolve("batch-import.mp4");
        Files.write(inboxFile, "import-video".getBytes(StandardCharsets.UTF_8));
        Files.setLastModifiedTime(inboxFile, FileTime.from(Instant.now().minusSeconds(30)));

        String requestBody = "{"
                + "\"file_names\":[\"batch-import.mp4\"],"
                + "\"description\":\"imported from inbox\""
                + "}";

        String response = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/admin/streaming/videos/inbox/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody)
                        .with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].title").value("batch-import"))
                .andExpect(jsonPath("$.data.items[0].status").value("PROCESSING"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        long videoId = objectMapper.readTree(response).path("data").path("items").get(0).path("video_id").asLong();
        verify(streamingProcessingService).processVideoAsync(videoId);

        StreamingVideo saved = streamingVideoRepository.findById(videoId).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(saved.getSourcePath()).contains("raw/" + videoId + "/source.mp4");
        org.assertj.core.api.Assertions.assertThat(Files.exists(inboxFile)).isFalse();
    }

    private Member createMember(String email, String role) {
        Member member = new Member();
        member.setEmail(email);
        member.setName("stream-user");
        member.setPassword("encoded-password");
        member.setRoles(List.of(role));
        return memberRepository.save(member);
    }

    private StreamingVideo createReadyVideo(String ownerEmail) throws Exception {
        Member owner = memberRepository.findByEmail(ownerEmail).orElseThrow();
        StreamingVideo video = new StreamingVideo();
        video.setCreatedBy(owner);
        video.setTitle("Ready video");
        video.setDescription("ready");
        video.setStatus(StreamingVideo.Status.READY);
        video.setSourceExtension("mp4");
        video.setContentType("video/mp4");
        video.setFileSize(128L);
        video.setSourcePath("raw/pending/source.mp4");
        StreamingVideo saved = streamingVideoRepository.save(video);

        Path playlistDir = streamingStorageService.prepareHlsDirectory(saved.getVideoId());
        Files.writeString(playlistDir.resolve("index.m3u8"), "#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:5,\nsegment_00000.ts\n");
        Files.write(playlistDir.resolve("segment_00000.ts"), "segment".getBytes(StandardCharsets.UTF_8));

        Path thumbnailPath = streamingStorageService.prepareThumbnailPath(saved.getVideoId());
        Files.write(thumbnailPath, "jpeg".getBytes(StandardCharsets.UTF_8));

        saved.markReady(
                "hls/" + saved.getVideoId() + "/index.m3u8",
                "thumb/" + saved.getVideoId() + "/thumbnail.jpg",
                5L
        );
        return streamingVideoRepository.save(saved);
    }

    private StreamingVideo createProcessingVideoWithFiles(String ownerEmail) throws Exception {
        Member owner = memberRepository.findByEmail(ownerEmail).orElseThrow();
        StreamingVideo video = new StreamingVideo();
        video.setCreatedBy(owner);
        video.setTitle("Processing video");
        video.setDescription("processing");
        video.setStatus(StreamingVideo.Status.PROCESSING);
        video.setSourceExtension("mp4");
        video.setContentType("video/mp4");
        video.setFileSize(128L);
        video.setSourcePath("raw/pending/source.mp4");
        StreamingVideo saved = streamingVideoRepository.save(video);

        Path playlistDir = streamingStorageService.prepareHlsDirectory(saved.getVideoId());
        Files.writeString(playlistDir.resolve("index.m3u8"), "#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:5,\nsegment_00000.ts\n");
        Files.write(playlistDir.resolve("segment_00000.ts"), "segment".getBytes(StandardCharsets.UTF_8));

        Path thumbnailPath = streamingStorageService.prepareThumbnailPath(saved.getVideoId());
        Files.write(thumbnailPath, "jpeg".getBytes(StandardCharsets.UTF_8));

        saved.setPlaylistPath("hls/" + saved.getVideoId() + "/index.m3u8");
        saved.setThumbnailPath("thumb/" + saved.getVideoId() + "/thumbnail.jpg");
        return streamingVideoRepository.save(saved);
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@test.com";
    }
}
