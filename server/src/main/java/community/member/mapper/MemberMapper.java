package community.member.mapper;

import community.member.dto.LevelDto;
import community.member.dto.MemberDto;
import community.member.entity.Level;
import community.member.entity.Member;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface MemberMapper {
    int PROFILE_OBJECT_KEY_MAX_LENGTH = 512;

    Member memberPostToMember(MemberDto.Post requestBody);
    Member memberPatchToMember(MemberDto.Patch requestBody);

    @Mapping(target = "profileUrl", expression = "java(normalizeProfileUrl(member.getProfileUrl()))")
    MemberDto.Response memberToMemberResponse(Member member, LevelDto levelDto);

    List<MemberDto.Response> membersToMemberResponses(List<Member> members);

    LevelDto levelToLevelResponse(Level level);
    List<LevelDto> levelsToLevelResponseList(List<Level> levels);
    List<MemberDto.donationRanks> membersToDonationRanks(List<Member> members);

    default String normalizeProfileUrl(String profileUrl) {
        if (profileUrl == null || profileUrl.isBlank()) {
            return profileUrl;
        }

        if (profileUrl.startsWith("/api/image/view")) {
            return isValidProfileObjectKey(extractQueryParam(profileUrl, "path")) ? profileUrl : null;
        }

        if (profileUrl.startsWith("/upload-files/")) {
            return toProfileProxyUrl(profileUrl.replaceFirst("^/upload-files/", ""));
        }

        if (!(profileUrl.startsWith("http://") || profileUrl.startsWith("https://"))) {
            return profileUrl;
        }

        try {
            URI uri = URI.create(profileUrl);
            String path = uri.getPath();
            if (path == null || path.isBlank()) {
                return profileUrl;
            }

            if ("/api/image/view".equals(path)) {
                return isTrustedProfileStorageUrl(uri) && isValidProfileObjectKey(extractQueryParam(profileUrl, "path"))
                        ? toProfileProxyUrl(extractQueryParam(profileUrl, "path"))
                        : null;
            }

            if (!isTrustedProfileStorageUrl(uri)) {
                return profileUrl;
            }

            String objectKey = extractStorageObjectKey(path);

            // 기존 데이터도 same-origin proxy 경로로 보정해 mixed content/접근 이슈를 줄인다.
            // Normalize legacy direct URL to proxy path for production domain compatibility.
            return toProfileProxyUrl(objectKey);
        } catch (Exception ignored) {
            return profileUrl;
        }
    }

    private String extractStorageObjectKey(String rawPath) {
        String objectKey = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        if (objectKey.startsWith("upload-files/")) {
            return objectKey.substring("upload-files/".length());
        }
        int slashIndex = objectKey.indexOf('/');
        if (slashIndex > 0) {
            return objectKey.substring(slashIndex + 1);
        }
        return objectKey;
    }

    private String toProfileProxyUrl(String objectKey) {
        if (!isValidProfileObjectKey(objectKey)) {
            return null;
        }
        return "/api/image/view?path=" + URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
    }

    private boolean isInternalStorageUrl(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        return "localhost".equals(host)
                || "127.0.0.1".equals(host)
                || "minio".equals(host)
                || "host.docker.internal".equals(host)
                || uri.getPort() == 9000;
    }

    private boolean isTrustedProfileStorageUrl(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        return isInternalStorageUrl(uri)
                || "ctfmon.shop".equals(host)
                || "www.ctfmon.shop".equals(host);
    }

    private boolean isValidProfileObjectKey(String objectKey) {
        if (objectKey == null) {
            return false;
        }
        String normalized = objectKey.trim();
        if (normalized.isBlank()
                || normalized.length() > PROFILE_OBJECT_KEY_MAX_LENGTH
                || !normalized.startsWith("profile/")
                || normalized.startsWith("/")
                || normalized.contains("..")
                || normalized.contains("\\")
                || normalized.contains("?")
                || normalized.contains("#")
                || normalized.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }
        String lower = normalized.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg")
                || lower.endsWith(".jpeg")
                || lower.endsWith(".png")
                || lower.endsWith(".gif")
                || lower.endsWith(".webp")
                || lower.endsWith(".bmp");
    }

    private String extractQueryParam(String rawUrl, String name) {
        try {
            URI uri = URI.create(rawUrl);
            String rawQuery = uri.getRawQuery();
            if (rawQuery == null || rawQuery.isBlank()) {
                return null;
            }
            for (String part : rawQuery.split("&")) {
                int separator = part.indexOf('=');
                String rawName = separator >= 0 ? part.substring(0, separator) : part;
                if (name.equals(java.net.URLDecoder.decode(rawName, StandardCharsets.UTF_8))) {
                    return separator >= 0
                            ? java.net.URLDecoder.decode(part.substring(separator + 1), StandardCharsets.UTF_8)
                            : "";
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }
}
