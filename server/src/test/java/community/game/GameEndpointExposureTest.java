package community.game;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class GameEndpointExposureTest {

    @Test
    void deprecatedLuckyPlinkoEndpointsAreNotExposed() throws IOException {
        Path gameSourceRoot = Path.of("src/main/java/community/game");

        assertThat(gameSourceRoot.resolve("luckyPlinko")).doesNotExist();

        String source = readJavaSources(gameSourceRoot);
        assertThat(source)
                .doesNotContain("/dice/roll")
                .doesNotContain("/dice/reroll")
                .doesNotContain("/plinko/play")
                .doesNotContain("luckyPlinko")
                .doesNotContain("LuckyPlinko");
    }

    private String readJavaSources(Path root) throws IOException {
        StringBuilder source = new StringBuilder();
        try (Stream<Path> paths = Files.walk(root)) {
            paths
                    .filter(path -> path.toString().endsWith(".java"))
                    .forEach(path -> appendSource(source, path));
        }
        return source.toString();
    }

    private void appendSource(StringBuilder source, Path path) {
        try {
            source.append(Files.readString(path, StandardCharsets.UTF_8)).append('\n');
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read " + path, ex);
        }
    }
}
