package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import com.amazonaws.services.s3.model.S3Object;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageVariantService {

    private static final int DEFAULT_WIDTH = 640;
    private static final int[] ALLOWED_WIDTHS = {96, 160, 240, 320, 480, 640, 960, 1280, 1600};
    private static final String VARIANT_PREFIX = "image-variants/";
    private static final String IMMUTABLE_CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final AmazonS3Client amazonS3Client;
    private final ConcurrentHashMap<String, Long> modernFormatRetryAfterMillis = new ConcurrentHashMap<>();

    @Value("${cloud.aws.s3.bucket}")
    private String s3Bucket;

    @Value("${image.variant.ffmpeg-binary:${streaming.ffmpeg.binary:ffmpeg}}")
    private String ffmpegBinary;

    @Value("${image.variant.ffmpeg-timeout-seconds:10}")
    private long ffmpegTimeoutSeconds;

    @Value("${image.variant.modern-format-retry-delay-seconds:60}")
    private long modernFormatRetryDelaySeconds;

    public ImageVariant resolveVariant(String objectKey, Integer requestedWidth, String requestedFormat, String acceptHeader) {
        int width = normalizeWidth(requestedWidth);
        VariantFormat preferredFormat = selectPreferredFormat(objectKey, requestedFormat, acceptHeader);
        String preferredKey = variantObjectKey(objectKey, width, preferredFormat);
        ImageVariant existing = openVariantIfPresent(preferredKey, preferredFormat, isAutoFormat(requestedFormat));
        if (existing != null) {
            return existing;
        }

        try {
            createVariant(objectKey, preferredKey, width, preferredFormat);
            return openVariant(preferredKey, preferredFormat, isAutoFormat(requestedFormat));
        } catch (Exception ex) {
            if (!preferredFormat.modern) {
                if (ex instanceof BusinessLogicException) {
                    throw (BusinessLogicException) ex;
                }
                throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "failed to generate image variant.");
            }
            deferModernFormat(preferredFormat, objectKey, ex);
            VariantFormat fallbackFormat = fallbackFormatFor(objectKey);
            String fallbackKey = variantObjectKey(objectKey, width, fallbackFormat);
            ImageVariant fallback = openVariantIfPresent(fallbackKey, fallbackFormat, isAutoFormat(requestedFormat));
            if (fallback != null) {
                return fallback;
            }
            createVariant(objectKey, fallbackKey, width, fallbackFormat);
            return openVariant(fallbackKey, fallbackFormat, isAutoFormat(requestedFormat));
        }
    }

    private void createVariant(String objectKey, String variantKey, int width, VariantFormat format) {
        GeneratedImage generated = generateVariantBytes(objectKey, width, format);
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType(format.contentType);
        metadata.setContentLength(generated.bytes.length);
        metadata.setCacheControl(IMMUTABLE_CACHE_CONTROL);
        amazonS3Client.putObject(new PutObjectRequest(
                s3Bucket,
                variantKey,
                new ByteArrayInputStream(generated.bytes),
                metadata
        ));
    }

    private GeneratedImage generateVariantBytes(String objectKey, int width, VariantFormat format) {
        S3Object original = amazonS3Client.getObject(s3Bucket, objectKey);
        try {
            ObjectMetadata metadata = original.getObjectMetadata();
            if (metadata != null && metadata.getContentLength() > S3Service.INLINE_IMAGE_MAX_SIZE) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "image is too large for variant generation.");
            }
            byte[] sourceBytes = original.getObjectContent().readAllBytes();
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(sourceBytes));
            if (source == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "unsupported image source.");
            }
            BufferedImage resized = resize(applyExifOrientation(source, readExifOrientation(sourceBytes)), width, format == VariantFormat.JPEG);
            return new GeneratedImage(encode(resized, format));
        } catch (BusinessLogicException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "failed to generate image variant.");
        } finally {
            try {
                original.close();
            } catch (Exception ignored) {
            }
        }
    }

    private BufferedImage applyExifOrientation(BufferedImage source, int orientation) {
        if (orientation != 3 && orientation != 6 && orientation != 8) {
            return source;
        }
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        boolean quarterTurn = orientation == 6 || orientation == 8;
        BufferedImage target = new BufferedImage(
                quarterTurn ? sourceHeight : sourceWidth,
                quarterTurn ? sourceWidth : sourceHeight,
                source.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB
        );
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            if (!source.getColorModel().hasAlpha()) {
                graphics.setColor(Color.WHITE);
                graphics.fillRect(0, 0, target.getWidth(), target.getHeight());
            }
            if (orientation == 6) {
                graphics.translate(sourceHeight, 0);
                graphics.rotate(Math.PI / 2);
            } else if (orientation == 8) {
                graphics.translate(0, sourceWidth);
                graphics.rotate(-Math.PI / 2);
            } else {
                graphics.translate(sourceWidth, sourceHeight);
                graphics.rotate(Math.PI);
            }
            graphics.drawImage(source, 0, 0, null);
            return target;
        } finally {
            graphics.dispose();
        }
    }

    private int readExifOrientation(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length < 4 || readUnsignedShort(imageBytes, 0, false) != 0xFFD8) {
            return 1;
        }
        int offset = 2;
        while (offset + 4 <= imageBytes.length) {
            if ((imageBytes[offset] & 0xFF) != 0xFF) {
                return 1;
            }
            int marker = imageBytes[offset + 1] & 0xFF;
            offset += 2;
            if (marker == 0xDA || marker == 0xD9) {
                return 1;
            }
            if (marker >= 0xD0 && marker <= 0xD7) {
                continue;
            }
            if (offset + 2 > imageBytes.length) {
                return 1;
            }
            int segmentLength = readUnsignedShort(imageBytes, offset, false);
            if (segmentLength < 2 || offset + segmentLength > imageBytes.length) {
                return 1;
            }
            int segmentStart = offset + 2;
            int payloadLength = segmentLength - 2;
            if (marker == 0xE1 && payloadLength >= 14 && hasExifHeader(imageBytes, segmentStart)) {
                return readTiffOrientation(imageBytes, segmentStart + 6, payloadLength - 6);
            }
            offset += segmentLength;
        }
        return 1;
    }

    private boolean hasExifHeader(byte[] bytes, int offset) {
        return offset + 6 <= bytes.length
                && bytes[offset] == 'E'
                && bytes[offset + 1] == 'x'
                && bytes[offset + 2] == 'i'
                && bytes[offset + 3] == 'f'
                && bytes[offset + 4] == 0
                && bytes[offset + 5] == 0;
    }

    private int readTiffOrientation(byte[] bytes, int tiffOffset, int tiffLength) {
        if (tiffLength < 14 || tiffOffset + tiffLength > bytes.length) {
            return 1;
        }
        boolean littleEndian;
        int byteOrder = readUnsignedShort(bytes, tiffOffset, false);
        if (byteOrder == 0x4949) {
            littleEndian = true;
        } else if (byteOrder == 0x4D4D) {
            littleEndian = false;
        } else {
            return 1;
        }
        if (readUnsignedShort(bytes, tiffOffset + 2, littleEndian) != 42) {
            return 1;
        }
        int ifdOffset = readInt(bytes, tiffOffset + 4, littleEndian);
        int entryCountOffset = tiffOffset + ifdOffset;
        if (ifdOffset < 8 || entryCountOffset + 2 > tiffOffset + tiffLength) {
            return 1;
        }
        int entryCount = readUnsignedShort(bytes, entryCountOffset, littleEndian);
        int entryOffset = entryCountOffset + 2;
        for (int index = 0; index < entryCount; index++) {
            int current = entryOffset + (index * 12);
            if (current + 12 > tiffOffset + tiffLength) {
                return 1;
            }
            int tag = readUnsignedShort(bytes, current, littleEndian);
            int type = readUnsignedShort(bytes, current + 2, littleEndian);
            int count = readInt(bytes, current + 4, littleEndian);
            if (tag == 0x0112 && type == 3 && count >= 1) {
                return readUnsignedShort(bytes, current + 8, littleEndian);
            }
        }
        return 1;
    }

    private int readUnsignedShort(byte[] bytes, int offset, boolean littleEndian) {
        if (offset < 0 || offset + 2 > bytes.length) {
            return 0;
        }
        int first = bytes[offset] & 0xFF;
        int second = bytes[offset + 1] & 0xFF;
        return littleEndian ? (second << 8) | first : (first << 8) | second;
    }

    private int readInt(byte[] bytes, int offset, boolean littleEndian) {
        if (offset < 0 || offset + 4 > bytes.length) {
            return 0;
        }
        int first = bytes[offset] & 0xFF;
        int second = bytes[offset + 1] & 0xFF;
        int third = bytes[offset + 2] & 0xFF;
        int fourth = bytes[offset + 3] & 0xFF;
        if (littleEndian) {
            return (fourth << 24) | (third << 16) | (second << 8) | first;
        }
        return (first << 24) | (second << 16) | (third << 8) | fourth;
    }

    private byte[] encode(BufferedImage image, VariantFormat format) throws Exception {
        if (format == VariantFormat.WEBP || format == VariantFormat.AVIF) {
            return encodeWithFfmpeg(image, format);
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        String writerFormat = format == VariantFormat.PNG ? "png" : "jpg";
        if (!ImageIO.write(image, writerFormat, outputStream)) {
            throw new IllegalStateException("Image writer not found: " + writerFormat);
        }
        return outputStream.toByteArray();
    }

    private byte[] encodeWithFfmpeg(BufferedImage image, VariantFormat format) throws Exception {
        Path tempDir = Files.createDirectories(Path.of(System.getProperty("java.io.tmpdir"), "docky-image-variants"));
        Path input = Files.createTempFile(tempDir, "variant-", ".png");
        Path output = Files.createTempFile(tempDir, "variant-", "." + format.extension);
        try {
            ImageIO.write(image, "png", input.toFile());
            ProcessBuilder processBuilder;
            if (format == VariantFormat.WEBP) {
                processBuilder = new ProcessBuilder(
                        ffmpegBinary,
                        "-y",
                        "-hide_banner",
                        "-loglevel",
                        "error",
                        "-i",
                        input.toString(),
                        "-frames:v",
                        "1",
                        "-c:v",
                        "libwebp",
                        "-quality",
                        "82",
                        output.toString()
                );
            } else {
                processBuilder = new ProcessBuilder(
                        ffmpegBinary,
                        "-y",
                        "-hide_banner",
                        "-loglevel",
                        "error",
                        "-i",
                        input.toString(),
                        "-frames:v",
                        "1",
                        "-c:v",
                        "libaom-av1",
                        "-still-picture",
                        "1",
                        "-crf",
                        "32",
                        "-b:v",
                        "0",
                        output.toString()
                );
            }
            processBuilder.redirectErrorStream(true);
            Process process = processBuilder.start();
            boolean completed = process.waitFor(Math.max(1L, ffmpegTimeoutSeconds), TimeUnit.SECONDS);
            String log = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!completed) {
                process.destroyForcibly();
                throw new IllegalStateException("ffmpeg image conversion timed out.");
            }
            if (process.exitValue() != 0) {
                throw new IllegalStateException("ffmpeg image conversion failed: " + log);
            }
            return Files.readAllBytes(output);
        } finally {
            deleteTempFile(input);
            deleteTempFile(output);
        }
    }

    private BufferedImage resize(BufferedImage source, int requestedWidth, boolean flattenAlpha) {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        int targetWidth = Math.min(requestedWidth, sourceWidth);
        int targetHeight = Math.max(1, (int) Math.round(sourceHeight * (targetWidth / (double) sourceWidth)));
        boolean hasAlpha = source.getColorModel().hasAlpha() && !flattenAlpha;
        BufferedImage target = new BufferedImage(
                targetWidth,
                targetHeight,
                hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB
        );
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (!hasAlpha) {
                graphics.setColor(Color.WHITE);
                graphics.fillRect(0, 0, targetWidth, targetHeight);
            }
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
            return target;
        } finally {
            graphics.dispose();
        }
    }

    private ImageVariant openVariantIfPresent(String key, VariantFormat format, boolean varyAccept) {
        if (!amazonS3Client.doesObjectExist(s3Bucket, key)) {
            return null;
        }
        return openVariant(key, format, varyAccept);
    }

    private ImageVariant openVariant(String key, VariantFormat format, boolean varyAccept) {
        S3Object object = amazonS3Client.getObject(s3Bucket, key);
        ObjectMetadata metadata = object.getObjectMetadata();
        long contentLength = metadata == null ? -1L : metadata.getContentLength();
        String eTag = metadata == null ? null : metadata.getETag();
        Date lastModified = metadata == null ? null : metadata.getLastModified();
        return new ImageVariant(object, format.contentType, contentLength, eTag, lastModified, varyAccept);
    }

    private VariantFormat selectPreferredFormat(String objectKey, String requestedFormat, String acceptHeader) {
        String normalizedFormat = StringUtils.hasText(requestedFormat)
                ? requestedFormat.trim().toLowerCase(Locale.ROOT)
                : "auto";
        if ("avif".equals(normalizedFormat) && isModernFormatAvailable("avif")) {
            return VariantFormat.AVIF;
        }
        if ("webp".equals(normalizedFormat) && isModernFormatAvailable("webp")) {
            return VariantFormat.WEBP;
        }
        if ("png".equals(normalizedFormat)) {
            return VariantFormat.PNG;
        }
        if ("jpg".equals(normalizedFormat) || "jpeg".equals(normalizedFormat)) {
            return VariantFormat.JPEG;
        }

        String accept = String.valueOf(acceptHeader).toLowerCase(Locale.ROOT);
        if (accept.contains("image/avif") && isModernFormatAvailable("avif")) {
            return VariantFormat.AVIF;
        }
        if (accept.contains("image/webp") && isModernFormatAvailable("webp")) {
            return VariantFormat.WEBP;
        }
        return fallbackFormatFor(objectKey);
    }

    private boolean isModernFormatAvailable(String extension) {
        Long retryAfterMillis = modernFormatRetryAfterMillis.get(extension);
        if (retryAfterMillis == null) {
            return true;
        }
        long now = System.currentTimeMillis();
        if (now >= retryAfterMillis) {
            modernFormatRetryAfterMillis.remove(extension, retryAfterMillis);
            return true;
        }
        return false;
    }

    private void deferModernFormat(VariantFormat format, String objectKey, Exception exception) {
        long retryDelayMillis = TimeUnit.SECONDS.toMillis(Math.max(5L, modernFormatRetryDelaySeconds));
        modernFormatRetryAfterMillis.put(format.extension, System.currentTimeMillis() + retryDelayMillis);
        log.warn(
                "Image {} variant generation failed for {}. Falling back and retrying after {} seconds.",
                format.extension,
                objectKey,
                TimeUnit.MILLISECONDS.toSeconds(retryDelayMillis),
                exception
        );
    }

    private VariantFormat fallbackFormatFor(String objectKey) {
        String lower = objectKey.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".bmp") ? VariantFormat.PNG : VariantFormat.JPEG;
    }

    private boolean isAutoFormat(String requestedFormat) {
        return !StringUtils.hasText(requestedFormat) || "auto".equalsIgnoreCase(requestedFormat.trim());
    }

    private int normalizeWidth(Integer requestedWidth) {
        int width = requestedWidth == null ? DEFAULT_WIDTH : requestedWidth;
        if (width <= ALLOWED_WIDTHS[0]) {
            return ALLOWED_WIDTHS[0];
        }
        for (int allowedWidth : ALLOWED_WIDTHS) {
            if (width <= allowedWidth) {
                return allowedWidth;
            }
        }
        return ALLOWED_WIDTHS[ALLOWED_WIDTHS.length - 1];
    }

    private String variantObjectKey(String objectKey, int width, VariantFormat format) {
        return VARIANT_PREFIX + objectKey + "/" + width + "." + format.extension;
    }

    private void deleteTempFile(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (Exception ignored) {
        }
    }

    private enum VariantFormat {
        JPEG("jpg", "image/jpeg", false),
        PNG("png", "image/png", false),
        WEBP("webp", "image/webp", true),
        AVIF("avif", "image/avif", true);

        private final String extension;
        private final String contentType;
        private final boolean modern;

        VariantFormat(String extension, String contentType, boolean modern) {
            this.extension = extension;
            this.contentType = contentType;
            this.modern = modern;
        }
    }

    @Getter
    @RequiredArgsConstructor
    public static class ImageVariant {
        private final S3Object s3Object;
        private final String contentType;
        private final long contentLength;
        private final String eTag;
        private final Date lastModified;
        private final boolean varyAccept;
    }

    private static class GeneratedImage {
        private final byte[] bytes;

        private GeneratedImage(byte[] bytes) {
            this.bytes = bytes;
        }
    }
}
