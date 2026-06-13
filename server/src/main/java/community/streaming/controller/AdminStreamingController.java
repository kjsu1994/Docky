package community.streaming.controller;

import community.common.dto.SingleResponseDto;
import community.streaming.dto.StreamingVideoDto;
import community.streaming.service.StreamingVideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.Valid;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

@RestController
@RequestMapping("/admin/streaming/videos")
@Validated
@RequiredArgsConstructor
public class AdminStreamingController {

    private final StreamingVideoService streamingVideoService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.Response>> createVideo(
            @Valid @ModelAttribute StreamingVideoDto.CreateRequest requestBody,
            @ModelAttribute("file") MultipartFile file) {
        return new ResponseEntity<>(
                new SingleResponseDto<>(streamingVideoService.createVideo(requestBody.getTitle(), requestBody.getDescription(), file)),
                HttpStatus.CREATED
        );
    }

    @PostMapping(path = "/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.ListResponse>> createVideos(
            @RequestParam(value = "title", required = false) @Size(max = 200) String title,
            @RequestParam(value = "description", required = false) @Size(max = 1000) String description,
            @RequestParam("files") java.util.List<MultipartFile> files) {
        return new ResponseEntity<>(
                new SingleResponseDto<>(streamingVideoService.createVideos(title, description, files)),
                HttpStatus.CREATED
        );
    }

    @PostMapping(path = "/direct-upload", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.DirectUploadResponse>> createDirectUpload(
            @Valid @RequestBody StreamingVideoDto.DirectUploadRequest requestBody) {
        return ResponseEntity.ok(new SingleResponseDto<>(streamingVideoService.createDirectUpload(requestBody)));
    }

    @PostMapping(path = "/direct-upload/complete", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.Response>> completeDirectUpload(
            @Valid @RequestBody StreamingVideoDto.DirectUploadCompleteRequest requestBody) {
        return new ResponseEntity<>(
                new SingleResponseDto<>(streamingVideoService.completeDirectUpload(requestBody)),
                HttpStatus.CREATED
        );
    }

    @GetMapping
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.ListResponse>> getAdminVideos(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        return ResponseEntity.ok(new SingleResponseDto<>(streamingVideoService.getAdminVideos(page, size)));
    }

    @GetMapping("/inbox")
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.InboxListResponse>> getInboxFiles() {
        return ResponseEntity.ok(new SingleResponseDto<>(streamingVideoService.getInboxFiles()));
    }

    @PostMapping(path = "/inbox/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.ListResponse>> importInboxFiles(
            @Valid @RequestBody StreamingVideoDto.InboxImportRequest requestBody) {
        return new ResponseEntity<>(
                new SingleResponseDto<>(streamingVideoService.importInboxFiles(requestBody.getFileNames(), requestBody.getDescription())),
                HttpStatus.CREATED
        );
    }

    @DeleteMapping("/{video-id}")
    public ResponseEntity<Void> deleteVideo(@PathVariable("video-id") @Positive Long videoId) {
        streamingVideoService.deleteVideo(videoId);
        return ResponseEntity.noContent().build();
    }
}
