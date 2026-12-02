package com.papertrail.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link FileUtil} — streaming SHA-256 (duplicate detection)
 * and directory sizing. Pure unit tests: no Spring context, no database.
 */
class FileUtilTest {

    @Test
    void sha256OfMatchesKnownDigest(@TempDir Path dir) throws IOException {
        // SHA-256("abc") is a published test vector.
        Path file = dir.resolve("abc.txt");
        Files.writeString(file, "abc", StandardCharsets.UTF_8);
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                FileUtil.sha256Of(file));
    }

    @Test
    void sha256OfEmptyFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("empty.txt");
        Files.createFile(file);
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                FileUtil.sha256Of(file));
    }

    @Test
    void sha256OfMissingFileThrowsIoException(@TempDir Path dir) {
        assertThrows(IOException.class, () -> FileUtil.sha256Of(dir.resolve("nope.txt")));
    }

    @Test
    void dirSizeTotalsRegularFilesOnly(@TempDir Path dir) throws IOException {
        Files.write(dir.resolve("a.txt"), new byte[10]);
        Path sub = Files.createDirectories(dir.resolve("sub"));
        Files.write(sub.resolve("b.txt"), new byte[25]);
        assertEquals(35, FileUtil.dirSize(dir));
        assertEquals(0, FileUtil.dirSize(dir.resolve("missing")),
                "a missing directory counts as 0, not an error");
    }
}
