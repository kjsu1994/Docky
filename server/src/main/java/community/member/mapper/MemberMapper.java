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

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface MemberMapper {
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
            return profileUrl;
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

            String objectKey = path.startsWith("/") ? path.substring(1) : path;

            // MinIO URL(path like /bucket/key) -> key only.
            int slashIndex = objectKey.indexOf('/');
            if (slashIndex > 0) {
                objectKey = objectKey.substring(slashIndex + 1);
            }

            if (objectKey.isBlank()) {
                return profileUrl;
            }

            // 기존 데이터도 same-origin proxy 경로로 보정해 mixed content/접근 이슈를 줄인다.
            // Normalize legacy direct URL to proxy path for production domain compatibility.
            return "/api/image/view?path=" + URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return profileUrl;
        }
    }
}
