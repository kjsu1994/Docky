package community.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "streaming")
public class StreamingProperties {

    private Storage storage = new Storage();
    private Upload upload = new Upload();
    private Ffmpeg ffmpeg = new Ffmpeg();
    private Hls hls = new Hls();

    @Getter
    @Setter
    public static class Storage {
        private String root = "C:/compose/minio-data/streaming";
    }

    @Getter
    @Setter
    public static class Upload {
        private long maxBytes = 3221225472L; // 3GB
        private int presignedExpireMinutes = 15;
    }

    @Getter
    @Setter
    public static class Ffmpeg {
        private String binary = "ffmpeg";
        private String ffprobeBinary = "ffprobe";
        private long timeoutSeconds = 10_800L;
    }

    @Getter
    @Setter
    public static class Hls {
        private int segmentDuration = 10;
    }
}
