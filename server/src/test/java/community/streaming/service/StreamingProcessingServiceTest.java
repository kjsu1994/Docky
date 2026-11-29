package community.streaming.service;

import community.config.StreamingProperties;
import community.streaming.entity.StreamingVideo;
import community.streaming.repository.StreamingVideoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StreamingProcessingServiceTest {

    @Test
    void processVideoAsyncRunsFfmpegOutsideDbTransactionAndPublishesStatusEvent() throws Exception {
        Method method = StreamingProcessingService.class.getMethod("processVideoAsync", Long.class);
        assertThat(method.getAnnotation(Transactional.class)).isNull();

        StreamingVideoRepository repository = mock(StreamingVideoRepository.class);
        StreamingStorageService storageService = mock(StreamingStorageService.class);
        StreamingTranscoder transcoder = mock(StreamingTranscoder.class);
        StreamingProperties properties = new StreamingProperties();
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

        StreamingVideo video = new StreamingVideo();
        ReflectionTestUtils.setField(video, "videoId", 5L);
        video.setSourcePath("raw/5/source.mp4");
        when(repository.findById(5L)).thenReturn(Optional.of(video));
        when(repository.save(any(StreamingVideo.class))).thenAnswer(inv -> inv.getArgument(0));
        when(storageService.resolveSourcePath("raw/5/source.mp4")).thenReturn(Path.of("raw/5/source.mp4"));
        when(storageService.prepareHlsDirectory(5L)).thenReturn(Path.of("hls/5"));
        when(storageService.prepareThumbnailPath(5L)).thenReturn(Path.of("thumb/5/thumbnail.jpg"));

        AtomicBoolean insideTx = new AtomicBoolean(false);
        AtomicBoolean transcodedInsideTx = new AtomicBoolean(false);
        AtomicInteger txCount = new AtomicInteger(0);

        TransactionOperations txOps = new TransactionOperations() {
            @Override
            public <T> T execute(TransactionCallback<T> action) throws TransactionException {
                txCount.incrementAndGet();
                insideTx.set(true);
                try {
                    return action.doInTransaction(mock(TransactionStatus.class));
                } finally {
                    insideTx.set(false);
                }
            }
        };

        when(transcoder.transcode(any(), any(), any(), anyInt())).thenAnswer(inv -> {
            transcodedInsideTx.set(insideTx.get());
            return new StreamingTranscoder.TranscodeResult(42L);
        });

        StreamingProcessingService service = new StreamingProcessingService(
                repository,
                storageService,
                transcoder,
                properties
        );
        ReflectionTestUtils.setField(service, "transactionOperations", txOps);
        ReflectionTestUtils.setField(service, "eventPublisher", eventPublisher);

        service.processVideoAsync(5L);

        assertThat(transcodedInsideTx.get()).isFalse();
        assertThat(txCount.get()).isEqualTo(2);
        assertThat(video.getStatus()).isEqualTo(StreamingVideo.Status.READY);
        verify(eventPublisher).publishEvent(any(StreamingProcessingService.VideoStatusChangedEvent.class));
    }
}
