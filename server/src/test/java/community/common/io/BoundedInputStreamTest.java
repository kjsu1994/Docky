package community.common.io;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BoundedInputStreamTest {

    @Test
    void readsWhenInputStaysWithinLimit() throws Exception {
        byte[] source = new byte[] {1, 2, 3};

        try (BoundedInputStream inputStream = new BoundedInputStream(new ByteArrayInputStream(source), 3)) {
            assertArrayEquals(source, inputStream.readAllBytes());
        }
    }

    @Test
    void throwsWhenInputExceedsLimit() {
        byte[] source = new byte[] {1, 2, 3, 4};

        try (BoundedInputStream inputStream = new BoundedInputStream(new ByteArrayInputStream(source), 3)) {
            assertThrows(IOException.class, inputStream::readAllBytes);
        } catch (IOException ex) {
            throw new AssertionError(ex);
        }
    }

    @Test
    void rejectsNegativeLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> new BoundedInputStream(new ByteArrayInputStream(new byte[0]), -1));
    }
}
