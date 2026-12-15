package com.weedrice.whiteboard.domain.file.service;

import com.weedrice.whiteboard.domain.file.dto.FileSimpleResponse;
import com.weedrice.whiteboard.domain.file.dto.FileUploadResponse;
import com.weedrice.whiteboard.domain.file.entity.File;
import com.weedrice.whiteboard.domain.file.service.FileUploadValidationPolicy.ValidatedUpload;
import com.weedrice.whiteboard.domain.user.service.UserWritableResolver;
import com.weedrice.whiteboard.global.common.util.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class FileUploadService {

    private final UserWritableResolver userWritableResolver;
    private final FileStorageService fileStorageService;
    private final FileUploadValidationPolicy validationPolicy;
    private final FileUploadStateCommand stateCommand;
    private final FileImageVariantGenerator imageVariantGenerator;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FileUploadResponse uploadFile(Long uploaderId, MultipartFile multipartFile) {
        return uploadFile(uploaderId, multipartFile, FileUploadTarget.GENERIC);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FileUploadResponse uploadFile(Long uploaderId, MultipartFile multipartFile, FileUploadTarget target) {
        File file = processUpload(uploaderId, multipartFile, target);
        return FileUploadResponse.from(file);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FileSimpleResponse uploadSimpleFile(Long uploaderId, MultipartFile multipartFile) {
        return uploadSimpleFile(uploaderId, multipartFile, FileUploadTarget.GENERIC);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public FileSimpleResponse uploadSimpleFile(Long uploaderId, MultipartFile multipartFile,
            FileUploadTarget target) {
        File file = processUpload(uploaderId, multipartFile, target);
        return FileSimpleResponse.from(file);
    }

    private File processUpload(Long uploaderId, MultipartFile multipartFile, FileUploadTarget target) {
        ValidatedUpload validatedUpload = validationPolicy.validate(multipartFile, target);
        userWritableResolver.resolve(uploaderId);
        ImageSnapshot image = ImageSnapshot.fromUpload(multipartFile, validatedUpload);
        String storedFileName = ImageSnapshot.CLEAN_PREFIX
                + fileStorageService.generateStoredFileName(validatedUpload.originalFilename());
        File pendingUploadFile = stateCommand.createPendingUploadRecord(
                storedFileName,
                validatedUpload.originalFilename(),
                image.getSize(),
                validatedUpload.detectedMimeType(),
                validatedUpload.width() > 0 ? validatedUpload.width() : null,
                validatedUpload.height() > 0 ? validatedUpload.height() : null,
                validatedUpload.width() > 0 && validatedUpload.height() > 0
                        ? FileImageVariantGenerator.expectedVariantCount(
                        validatedUpload.width(), validatedUpload.height())
                        : null,
                uploaderId);
        try {
            fileStorageService.storeFileAs(image, validatedUpload.detectedMimeType(), storedFileName);
            boolean reconciled = imageVariantGenerator.generateVariants(
                    pendingUploadFile, image, validatedUpload);
            if (reconciled) {
                stateCommand.markVariantReconciled(
                        pendingUploadFile.getFileId(),
                        validatedUpload.width(),
                        validatedUpload.height(),
                        FileImageVariantGenerator.expectedVariantCount(
                                validatedUpload.width(), validatedUpload.height()),
                        FileVariantCleanupWorker.RECONCILIATION_VERSION);
            }
            return stateCommand.completePendingUpload(pendingUploadFile.getFileId());
        } catch (Exception e) {
            try {
                stateCommand.requestPendingUploadDeletion(pendingUploadFile.getFileId());
            } catch (Exception cleanupException) {
                e.addSuppressed(cleanupException);
            }
            throw e;
        }
    }
}
