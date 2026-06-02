package community.member.mapper;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.assertj.core.api.Assertions.assertThat;

class MemberMapperProfileUrlTest {
    private final MemberMapper mapper = Mappers.getMapper(MemberMapper.class);

    @Test
    void normalizeProfileUrlConvertsOnlyInternalProfileObjectsToImageProxy() {
        assertThat(mapper.normalizeProfileUrl("http://localhost:9000/upload-files/profile/avatar.png"))
                .isEqualTo("/api/image/view?path=profile%2Favatar.png");
        assertThat(mapper.normalizeProfileUrl("https://ctfmon.shop/upload-files/profile/avatar.webp"))
                .isEqualTo("/api/image/view?path=profile%2Favatar.webp");
        assertThat(mapper.normalizeProfileUrl("/upload-files/profile/avatar.jpg"))
                .isEqualTo("/api/image/view?path=profile%2Favatar.jpg");
    }

    @Test
    void normalizeProfileUrlKeepsExternalOauthImageUrlsUnchanged() {
        String googleProfileUrl = "https://lh3.googleusercontent.com/a/avatar";
        String externalUploadLikeUrl = "https://example.com/upload-files/profile/avatar.png";

        assertThat(mapper.normalizeProfileUrl(googleProfileUrl)).isEqualTo(googleProfileUrl);
        assertThat(mapper.normalizeProfileUrl(externalUploadLikeUrl)).isEqualTo(externalUploadLikeUrl);
    }

    @Test
    void normalizeProfileUrlRejectsUnsafeImageProxyPaths() {
        assertThat(mapper.normalizeProfileUrl("/api/image/view?path=profile%2Favatar.webp"))
                .isEqualTo("/api/image/view?path=profile%2Favatar.webp");
        assertThat(mapper.normalizeProfileUrl("/api/image/view?path=boards%2F1%2Favatar.png")).isNull();
        assertThat(mapper.normalizeProfileUrl("/api/image/view?path=profile%2F..%2Fsecret.png")).isNull();
        assertThat(mapper.normalizeProfileUrl("http://localhost:9000/upload-files/boards/1/avatar.png"))
                .isNull();
        assertThat(mapper.normalizeProfileUrl("https://ctfmon.shop/api/image/view?path=boards%2F1%2Favatar.png"))
                .isNull();
    }
}
