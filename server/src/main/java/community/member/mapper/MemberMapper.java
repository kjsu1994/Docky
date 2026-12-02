package community.member.mapper;

import community.member.dto.LevelDto;
import community.member.dto.MemberDto;
import community.member.entity.Level;
import community.member.entity.Member;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;
import java.util.stream.Collectors;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface MemberMapper {
    Member memberPostToMember(MemberDto.Post requestBody);
    Member memberPatchToMember(MemberDto.Patch requestBody);

    @Mapping(source = "member.memberId", target = "memberId")
    @Mapping(target = "profileUrl", expression = "java(member == null ? null : community.member.support.ProfileUrlNormalizer.normalize(member.getProfileUrl()))")
    MemberDto.Response memberToMemberResponse(Member member, LevelDto levelDto);

    default List<MemberDto.Response> membersToMemberResponses(List<Member> members) {
        if (members == null) {
            return null;
        }
        return members.stream()
                .map(member -> memberToMemberResponse(member, memberLevelToLevelResponse(member)))
                .collect(Collectors.toList());
    }

    default LevelDto memberLevelToLevelResponse(Member member) {
        if (member == null || member.getLevel() == null) {
            return null;
        }
        return levelToLevelResponse(member.getLevel());
    }

    LevelDto levelToLevelResponse(Level level);
    List<LevelDto> levelsToLevelResponseList(List<Level> levels);
}
