package com.automation.core.inspection.service.review;

import com.automation.core.inspection.dto.response.ReviewDocument;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Reads uploaded files that applications store as a path on local disk. A stored value is read only when it
 * resolves inside {@code uploads.root}, after normalising it and following links, so no stored value can reach
 * any other file. URLs (such as files committed by the old cloud storage) are never fetched.
 */
@Slf4j
@Component
public class StoredFileReader {

    private static final Map<String, String> TYPES = Map.of(
            "pdf", "application/pdf", "png", "image/png", "jpg", "image/jpeg", "jpeg", "image/jpeg",
            "gif", "image/gif", "webp", "image/webp", "doc", "application/msword",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private final Path root;

    public StoredFileReader(@Value("${uploads.root:/opt/uploads}") String root) {
        this.root = Paths.get(root).toAbsolutePath().normalize();
    }

    /** What the review shows about a stored file; never the path itself. */
    public ReviewDocument describe(String id, String label, String stored) {
        Optional<Path> path = resolve(stored);
        if (path.isEmpty() || !Files.isRegularFile(path.get()) || !insideRoot(path.get())) {
            return ReviewDocument.unavailable(id, label);
        }
        Path file = path.get();
        Long size;
        try {
            size = Files.size(file);
        } catch (IOException e) {
            size = null;
        }
        String fileName = file.getFileName().toString();
        return new ReviewDocument(id, label, fileName, contentType(fileName), size, true);
    }

    public DocumentFile read(String stored) {
        if (stored == null || stored.isBlank()) {
            throw ReviewFields.notUploaded();
        }
        Path file = resolve(stored).orElseThrow(ReviewFields::missing);
        if (!Files.isRegularFile(file) || !insideRoot(file)) {
            throw ReviewFields.missing();
        }
        try {
            String fileName = file.getFileName().toString();
            return new DocumentFile(fileName, contentType(fileName), Files.readAllBytes(file));
        } catch (IOException e) {
            log.warn("Could not read stored document {}", file, e);
            throw ReviewFields.missing();
        }
    }

    /** The stored value as a path inside the upload root, or empty when it is blank, a URL or outside it. */
    Optional<Path> resolve(String stored) {
        if (stored == null || stored.isBlank()) {
            return Optional.empty();
        }
        if (stored.contains("://")) {
            return Optional.empty();
        }
        try {
            Path path = Paths.get(stored.strip());
            Path absolute = (path.isAbsolute() ? path : root.resolve(path)).normalize();
            if (!absolute.startsWith(root)) {
                log.warn("Refused a stored document path outside the upload directory");
                return Optional.empty();
            }
            return Optional.of(absolute);
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    /** Checked again on the real path, so a link inside the root cannot point outside it. */
    private boolean insideRoot(Path file) {
        try {
            return file.toRealPath().startsWith(root.toRealPath());
        } catch (IOException e) {
            return false;
        }
    }

    private static String contentType(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return TYPES.getOrDefault(extension, "application/octet-stream");
    }
}
