package com.automation.core.inspection.service.review;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** A document's bytes, ready to send. */
public record DocumentFile(String fileName, String contentType, byte[] content) {

    /** The file shown inline, never sniffed as another type and never cached. */
    public ResponseEntity<byte[]> inline(String fallbackName) {
        String name = fileName != null ? fileName : fallbackName;
        String type = contentType != null ? contentType : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(type))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(name, StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(content);
    }
}
