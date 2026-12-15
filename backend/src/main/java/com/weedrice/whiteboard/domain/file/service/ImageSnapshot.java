package com.weedrice.whiteboard.domain.file.service;

import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.http.Abortable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** One bounded snapshot shared by storage, variant generation and original-image filtering. */
record ImageSnapshot(String originalName, String mimeType, byte[] contents, int orientation) implements MultipartFile {

    // Only the server assigns object keys. Older objects are filtered lazily without rewriting storage.
    static final String CLEAN_PREFIX = "meta1-";

    static ImageSnapshot fromUpload(MultipartFile source, FileUploadValidationPolicy.ValidatedUpload upload) {
        try {
            return read(source.getInputStream(), upload.originalFilename(), upload.detectedMimeType());
        } catch (IllegalArgumentException invalid) {
            throw new BusinessException(ErrorCode.INVALID_FILE_TYPE);
        } catch (IOException error) {
            throw new BusinessException(ErrorCode.FILE_UPLOAD_ERROR);
        }
    }

    static ImageSnapshot read(InputStream source, String name, String mimeType) throws IOException {
        byte[] data;
        try (source) {
            boolean complete = false;
            try {
                data = source.readNBytes(Math.toIntExact(FileUploadValidationPolicy.MAX_FILE_SIZE) + 1);
                if (data.length > FileUploadValidationPolicy.MAX_FILE_SIZE) {
                    throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
                }
                complete = true;
            } finally {
                // Avoid draining a failed or oversized S3 response when closing its stream.
                if (!complete && source instanceof Abortable abortable) abortable.abort();
            }
        }
        if (data.length == 0) throw new BusinessException(ErrorCode.FILE_EMPTY);
        var clean = ImageMetadataSanitizer.sanitizeWithOrientation(data);
        return new ImageSnapshot(name, mimeType, clean.bytes(), clean.orientation());
    }

    @Override public String getName() { return "file"; }
    @Override public String getOriginalFilename() { return originalName; }
    @Override public String getContentType() { return mimeType; }
    @Override public boolean isEmpty() { return contents.length == 0; }
    @Override public long getSize() { return contents.length; }
    @Override public byte[] getBytes() { return contents.clone(); }
    @Override public InputStream getInputStream() { return new ByteArrayInputStream(contents); }
    @Override public void transferTo(java.io.File destination) throws IOException { transferTo(destination.toPath()); }
    @Override public void transferTo(Path destination) throws IOException {
        try (InputStream input = getInputStream()) { Files.copy(input, destination); }
    }
}
