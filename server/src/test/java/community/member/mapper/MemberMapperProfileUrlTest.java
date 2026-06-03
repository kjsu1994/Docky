package community.member.mapper;

import community.member.dto.MemberDto;
import community.member.entity.Member;
import community.member.support.ProfileUrlNormalizer;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.assertj.core.api.Assertions.assertThat;

class MemberMapperProfileUrlTest {

    @Test
    void memberPostMappingDoesNotApplyProfileUrlNormalizationToCredentials() {
        MemberMapper mapper = Mappers.getMapper(MemberMapper.class);
        MemberDto.Post request = new MemberDto.Post();
        request.setEmail("new-user@example.com");
        request.setName("new-user");
        request.setPhone("010-1234-5678");
        request.setAddress("Seoul");
        request.setPassword("Password1!");

        Member member = mapper.memberPostToMember(request);

        assertThat(member.getEmail()).isEqualTo("new-user@example.com");
        assertThat(member.getName()).isEqualTo("new-user");
        assertThat(member.getPhone()).isEqualTo("010-1234-5678");
        assertThat(member.getAddress()).isEqualTo("Seoul");
        assertThat(member.getPassword()).isEqualTo("Password1!");
    }

    @Test
    void memberResponseMappingNormalizesOnlyProfileUrl() {
        MemberMapper mapper = Mappers.getMapper(MemberMapper.class);
        Member member = new Member();
        member.setMemberId(1L);
        member.setEmail("profile-user@example.com");
        member.setName("profile-user");
        member.setProfileUrl("http://localhost:9000/upload-files/profile/avatar.png");

        MemberDto.Response response = mapper.memberToMemberResponse(member, null);

        assertThat(response.getEmail()).isEqualTo("profile-user@example.com");
        assertThat(response.getName()).isEqualTo("profile-user");
        assertThat(response.getProfileUrl()).isEqualTo("/api/image/view?path=profile%2Favatar.png");
    }

    @Test
    void normalizeProfileUrlConvertsOnlyInternalProfileObjectsToImageProxy() {
        assertThat(ProfileUrlNormalizer.normalize("http://localhost:9000/upload-files/profile/avatar.png"))
                .isEqualTo("/api/image/view?path=profile%2Favatar.png");
        assertThat(ProfileUrlNormalizer.normalize("https://ctfmon.shop/upload-files/profile/avatar.webp"))
                .isEqualTo("/api/image/view?path=profile%2Favatar.webp");
        assertThat(ProfileUrlNormalizer.normalize("/upload-files/profile/avatar.jpg"))
                .isEqualTo("/api/image/view?path=profile%2Favatar.jpg");
    }

    @Test
    void normalizeProfileUrlKeepsExternalOauthImageUrlsUnchanged() {
        String googleProfileUrl = "https://lh3.googleusercontent.com/a/avatar";
        String externalUploadLikeUrl = "https://example.com/upload-files/profile/avatar.png";

        assertThat(ProfileUrlNormalizer.normalize(googleProfileUrl)).isEqualTo(googleProfileUrl);
        assertThat(ProfileUrlNormalizer.normalize(externalUploadLikeUrl)).isEqualTo(externalUploadLikeUrl);
    }

    @Test
    void normalizeProfileUrlRejectsUnsafeImageProxyPaths() {
        assertThat(ProfileUrlNormalizer.normalize("/api/image/view?path=profile%2Favatar.webp"))
                .isEqualTo("/api/image/view?path=profile%2Favatar.webp");
        assertThat(ProfileUrlNormalizer.normalize("/api/image/view?path=boards%2F1%2Favatar.png")).isNull();
        assertThat(ProfileUrlNormalizer.normalize("/api/image/view?path=profile%2F..%2Fsecret.png")).isNull();
        assertThat(ProfileUrlNormalizer.normalize("http://localhost:9000/upload-files/boards/1/avatar.png"))
                .isNull();
        assertThat(ProfileUrlNormalizer.normalize("https://ctfmon.shop/api/image/view?path=boards%2F1%2Favatar.png"))
                .isNull();
    }

    @Test
    void normalizeProfileUrlRejectsUnsafeSchemesAndProtocolRelativeUrls() {
        assertThat(ProfileUrlNormalizer.normalize("javascript:alert(1)")).isNull();
        assertThat(ProfileUrlNormalizer.normalize("vbscript:msgbox(1)")).isNull();
        assertThat(ProfileUrlNormalizer.normalize("data:image/svg+xml,<svg onload=alert(1)>")).isNull();
        assertThat(ProfileUrlNormalizer.normalize("file:///etc/passwd")).isNull();
        assertThat(ProfileUrlNormalizer.normalize("//evil.example/profile.png")).isNull();
    }

    @Test
    void normalizeProfileUrlDoesNotTreatAnyPort9000HostAsInternalStorage() {
        String externalPort9000 = "http://example.com:9000/upload-files/profile/avatar.png";

        assertThat(ProfileUrlNormalizer.normalize(externalPort9000)).isEqualTo(externalPort9000);
    }
}
