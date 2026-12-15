package com.weedrice.whiteboard.domain.file.service;

import com.weedrice.whiteboard.domain.file.dto.FileDownloadResponse;
import com.weedrice.whiteboard.domain.file.entity.File;
import com.weedrice.whiteboard.domain.file.entity.FileVariant;
import com.weedrice.whiteboard.domain.file.entity.FileVariantType;
import com.weedrice.whiteboard.domain.file.entity.FileStorageStatus;
import com.weedrice.whiteboard.domain.file.repository.FileVariantRepository;
import com.weedrice.whiteboard.global.common.util.FileStorageService;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Service
@RequiredArgsConstructor
public class FileDownloadService {

    private final FileAccessService fileAccessService;
    private final FileStorageService fileStorageService;
    private final FileVariantRepository fileVariantRepository;

    public FileDownloadResponse downloadFile(Long fileId, Long viewerUserId) {
        FileAccessResult access = fileAccessService.getFileAccessForDownload(fileId, viewerUserId);
        File file = access.file();
        return toDownload(fileId, file, file.getFilePath(), file.getFileSize(), file.getMimeType(), access.cacheScope());
    }

    public FileDownloadResponse downloadVariantFile(Long fileId, FileVariantType variantType, Long viewerUserId) {
        FileAccessResult access = fileAccessService.getFileAccessForDownload(fileId, viewerUserId);
        File file = access.file();
        return fileVariantRepository.findByFileFileIdAndVariantTypeAndStorageStatus(
                        fileId, variantType, FileStorageStatus.ACTIVE)
                .map(variant -> toVariantDownload(fileId, file, variant, access.cacheScope()))
                .orElseGet(() -> toDownload(
                        fileId,
                        file,
                        file.getFilePath(),
                        file.getFileSize(),
                        file.getMimeType(),
                        access.cacheScope()));
    }

    private FileDownloadResponse toVariantDownload(
            Long fileId,
            File originalFile,
            FileVariant variant,
            FileAccessResult.CacheScope cacheScope) {
        return toDownload(
                fileId,
                originalFile,
                variant.getFilePath(),
                variant.getFileSize(),
                variant.getMimeType(),
                cacheScope);
    }

    private FileDownloadResponse toDownload(
            Long fileId,
            File originalFile,
            String storagePath,
            Long fileSize,
            String mimeType,
            FileAccessResult.CacheScope cacheScope) {
        boolean freshnessCacheable = cacheScope == FileAccessResult.CacheScope.PUBLIC_EMOTICON;
        boolean legacyOriginal = storagePath.equals(originalFile.getFilePath())
                && !storagePath.startsWith(ImageSnapshot.CLEAN_PREFIX)
                && isImage(originalFile);
        String cacheKey = legacyOriginal ? ImageSnapshot.CLEAN_PREFIX + storagePath : storagePath;
        String entityTag = freshnessCacheable ? createEntityTag(fileId, cacheKey, fileSize) : null;
        return new FileDownloadResponse(
                () -> legacyOriginal ? loadFilteredOriginal(originalFile) : fileStorageService.loadFile(storagePath),
                originalFile.getOriginalName(),
                mimeType,
                freshnessCacheable,
                entityTag);
    }

    private boolean isImage(File file) {
        String mime = file.getMimeType() == null ? "" : file.getMimeType().toLowerCase(Locale.ROOT);
        String name = file.getOriginalName() == null ? "" : file.getOriginalName().toLowerCase(Locale.ROOT);
        return mime.startsWith("image/jpeg") || mime.startsWith("image/jpg") || mime.startsWith("image/png")
                || mime.startsWith("image/gif") || mime.startsWith("image/webp")
                || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
                || name.endsWith(".webp") || name.endsWith(".gif");
    }

    private InputStream loadFilteredOriginal(File file) {
        InputStream stream = fileStorageService.loadFile(file.getFilePath());
        try {
            return ImageSnapshot.read(stream, file.getOriginalName(), file.getMimeType()).getInputStream();
        } catch (IOException | IllegalArgumentException | BusinessException failure) {
            throw new BusinessException(ErrorCode.FILE_LOAD_ERROR);
        }
    }

    private String createEntityTag(Long fileId, String storagePath, Long fileSize) {
        String source = fileId + ":" + storagePath + ":" + fileSize;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(source.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
