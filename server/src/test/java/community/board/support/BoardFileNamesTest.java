package community.board.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BoardFileNamesTest {

    @Test
    void boardObjectKeyUsesUniquePrefixAndSanitizedDisplayName() {
        String objectKey = BoardFileNames.buildBoardObjectKey(42L, "../my report #1.png");

        assertThat(objectKey).startsWith("boards/42/");
        assertThat(objectKey).endsWith("/my_report__1.png");
        assertThat(objectKey).doesNotContain("..");
        assertThat(BoardFileNames.toDisplayName(objectKey)).isEqualTo("my_report__1.png");
    }

    @Test
    void displayNameKeepsLegacyFileNameUnchanged() {
        assertThat(BoardFileNames.toDisplayName("legacy report.pdf")).isEqualTo("legacy report.pdf");
    }
}
