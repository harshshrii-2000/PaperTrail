package com.papertrail.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * File helpers: streaming SHA-256 and recursive directory sizing.
 */
public final class FileUtil {

    /** Read buffer for streaming hashes (8 KiB — constant memory for any file size). */
    private static final int HASH_BUFFER_SIZE = 8192;

    private FileUtil() {
    }

    /**
     * Stream-hash a file with SHA-256 (constant memory, safe for large files).
     *
     * @param path the file
     * @return lowercase hex digest
     * @throws IOException when the file cannot be read
     */
    public static String sha256Of(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // try-with-resources: the stream is always closed (core Java).
            try (InputStream in = Files.newInputStream(path);
                 DigestInputStream din = new DigestInputStream(in, digest)) {
                byte[] buf = new byte[HASH_BUFFER_SIZE];
                while (din.read(buf) != -1) {
                    // DigestInputStream updates the digest as bytes pass through.
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /**
     * Recursively total the byte size of a directory tree. Best-effort: a
     * missing directory counts as 0.
     *
     * @param dir the directory
     * @return total bytes
     */
    public static long dirSize(Path dir) {
        if (!Files.isDirectory(dir)) return 0;
        try (var stream = Files.walk(dir)) {
            return stream.filter(Files::isRegularFile)
                    .mapToLong(p -> {
                        try {
                            return Files.size(p);
                        } catch (IOException e) {
                            return 0;
                        }
                    })
                    .sum();
        } catch (IOException e) {
            return 0;
        }
    }
}
