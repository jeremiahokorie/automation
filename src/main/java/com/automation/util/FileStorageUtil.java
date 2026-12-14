package com.automation.util;

import org.springframework.core.io.Resource;
import org.springframework.core.io.FileSystemResource;
import com.automation.core.global.exception.ResourceNotFoundException;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

@Component
public class FileStorageUtil {
    private final Path rootLocation = Paths.get("uploads");

    public FileStorageUtil() throws IOException {
        if (!Files.exists(rootLocation)) {
            Files.createDirectories(rootLocation);
        }
    }

    public String store(byte[] content, String filename) throws IOException {
        Path destination = rootLocation.resolve(filename);
        Files.write(destination, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        return "/uploads/" + filename;
    }

    /** Opens a file by the URL that {@link #store} returned. */
    public Resource load(String url) {
        return find(url).orElseThrow(() -> new ResourceNotFoundException("File not found"));
    }

    /** Like {@link #load}, for callers that can recover from a missing file. */
    public Optional<Resource> find(String url) {
        Path file = rootLocation.resolve(Paths.get(url).getFileName());
        return Files.isReadable(file) ? Optional.of(new FileSystemResource(file)) : Optional.empty();
    }
}
