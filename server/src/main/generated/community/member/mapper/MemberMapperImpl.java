package community.member.mapper;

import community.member.dto.LevelDto;
import community.member.dto.MemberDto;
import community.member.entity.Level;
import community.member.entity.Member;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.processing.Generated;
import org.springframework.stereotype.Component;

@Generated(
    value = "org.mapstruct.ap.MappingProcessor",
    date = "2026-03-06T01:29:37+0900",
    comments = "version: 1.5.3.Final, compiler: IncrementalProcessingEnvironment from gradle-language-java-7.6.1.jar, environment: Java 17.0.13 (Eclipse Adoptium)"
)
@Component
public class MemberMapperImpl implements MemberMapper {

    @Override
    public Member memberPostToMember(MemberDto.Post requestBody) {
        if ( requestBody == null ) {
            return null;
        }

        Member member = new Member();

        member.setName( normalizeProfileUrl( requestBody.getName() ) );
        member.setEmail( normalizeProfileUrl( requestBody.getEmail() ) );
        member.setPhone( normalizeProfileUrl( requestBody.getPhone() ) );
        member.setAddress( normalizeProfileUrl( requestBody.getAddress() ) );
        member.setPassword( normalizeProfileUrl( requestBody.getPassword() ) );

        return member;
    }

    @Override
    public Member memberPatchToMember(MemberDto.Patch requestBody) {
        if ( requestBody == null ) {
            return null;
        }

        Member member = new Member();

        member.setMemberId( requestBody.getMemberId() );
        member.setMemberStatus( requestBody.getMemberStatus() );
        member.setName( normalizeProfileUrl( requestBody.getName() ) );
        member.setPhone( normalizeProfileUrl( requestBody.getPhone() ) );
        member.setAddress( normalizeProfileUrl( requestBody.getAddress() ) );
        member.setPassword( normalizeProfileUrl( requestBody.getPassword() ) );

        return member;
    }

    @Override
    public MemberDto.Response memberToMemberResponse(Member member, LevelDto levelDto) {
        if ( member == null && levelDto == null ) {
            return null;
        }

        long memberId = 0L;
        String email = null;
        String name = null;
        String phone = null;
        String address = null;
        String point = null;
        String treeCount = null;
        Member.MemberStatus memberStatus = null;
        Member.AuthProvider authProvider = null;
        if ( member != null ) {
            memberId = member.getMemberId();
            email = normalizeProfileUrl( member.getEmail() );
            name = normalizeProfileUrl( member.getName() );
            phone = normalizeProfileUrl( member.getPhone() );
            address = normalizeProfileUrl( member.getAddress() );
            point = String.valueOf( member.getPoint() );
            treeCount = String.valueOf( member.getTreeCount() );
            memberStatus = member.getMemberStatus();
            authProvider = member.getAuthProvider();
        }
        LevelDto levelDto1 = null;
        levelDto1 = levelDto;

        String profileUrl = normalizeProfileUrl(member.getProfileUrl());

        MemberDto.Response response = new MemberDto.Response( memberId, email, name, phone, address, point, treeCount, profileUrl, memberStatus, authProvider, levelDto1 );

        return response;
    }

    @Override
    public List<MemberDto.Response> membersToMemberResponses(List<Member> members) {
        if ( members == null ) {
            return null;
        }

        List<MemberDto.Response> list = new ArrayList<MemberDto.Response>( members.size() );
        for ( Member member : members ) {
            list.add( memberToResponse( member ) );
        }

        return list;
    }

    @Override
    public LevelDto levelToLevelResponse(Level level) {
        if ( level == null ) {
            return null;
        }

        LevelDto levelDto = new LevelDto();

        levelDto.setUserName( normalizeProfileUrl( level.getUserName() ) );
        levelDto.setLevel( level.getLevel() );
        levelDto.setLevelExp( level.getLevelExp() );
        levelDto.setTotalExp( level.getTotalExp() );
        levelDto.setRequiredExp( level.getRequiredExp() );

        return levelDto;
    }

    @Override
    public List<LevelDto> levelsToLevelResponseList(List<Level> levels) {
        if ( levels == null ) {
            return null;
        }

        List<LevelDto> list = new ArrayList<LevelDto>( levels.size() );
        for ( Level level : levels ) {
            list.add( levelToLevelResponse( level ) );
        }

        return list;
    }

    @Override
    public List<MemberDto.donationRanks> membersToDonationRanks(List<Member> members) {
        if ( members == null ) {
            return null;
        }

        List<MemberDto.donationRanks> list = new ArrayList<MemberDto.donationRanks>( members.size() );
        for ( Member member : members ) {
            list.add( memberTodonationRanks( member ) );
        }

        return list;
    }

    protected MemberDto.Response memberToResponse(Member member) {
        if ( member == null ) {
            return null;
        }

        long memberId = 0L;
        String email = null;
        String name = null;
        String phone = null;
        String address = null;
        String point = null;
        String treeCount = null;
        String profileUrl = null;
        Member.MemberStatus memberStatus = null;
        Member.AuthProvider authProvider = null;

        memberId = member.getMemberId();
        email = normalizeProfileUrl( member.getEmail() );
        name = normalizeProfileUrl( member.getName() );
        phone = normalizeProfileUrl( member.getPhone() );
        address = normalizeProfileUrl( member.getAddress() );
        point = String.valueOf( member.getPoint() );
        treeCount = String.valueOf( member.getTreeCount() );
        profileUrl = normalizeProfileUrl( member.getProfileUrl() );
        memberStatus = member.getMemberStatus();
        authProvider = member.getAuthProvider();

        LevelDto levelDto = null;

        MemberDto.Response response = new MemberDto.Response( memberId, email, name, phone, address, point, treeCount, profileUrl, memberStatus, authProvider, levelDto );

        return response;
    }

    protected MemberDto.donationRanks memberTodonationRanks(Member member) {
        if ( member == null ) {
            return null;
        }

        String name = null;
        String treeCount = null;

        name = normalizeProfileUrl( member.getName() );
        treeCount = String.valueOf( member.getTreeCount() );

        MemberDto.donationRanks donationRanks = new MemberDto.donationRanks( name, treeCount );

        return donationRanks;
    }
}
