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

    @Test
    void boardObjectKeyValidationRequiresMatchingBoardPrefix() {
        assertThat(BoardFileNames.isValidBoardObjectKey(42L, "boards/42/uuid/report.pdf")).isTrue();
        assertThat(BoardFileNames.isValidBoardObjectKey(42L, "boards/41/uuid/report.pdf")).isFalse();
        assertThat(BoardFileNames.isValidBoardObjectKey(42L, "chat/uuid/report.pdf")).isFalse();
        assertThat(BoardFileNames.isValidBoardObjectKey(42L, "boards/42/../secret.pdf")).isFalse();
        assertThat(BoardFileNames.isValidBoardObjectKey(42L, "boards/42/uuid/report?.pdf")).isFalse();
    }
}
