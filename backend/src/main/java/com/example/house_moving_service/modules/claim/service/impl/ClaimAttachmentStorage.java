package com.example.house_moving_service.modules.claim.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.common.storage.FileStorageService;
import com.example.house_moving_service.common.storage.StorageException;
import com.example.house_moving_service.common.storage.StorageProperties;
import com.example.house_moving_service.modules.claim.dto.response.ClaimAttachmentResponse;
import com.example.house_moving_service.modules.claim.entity.Claim;
import com.example.house_moving_service.modules.claim.entity.ClaimAttachment;
import com.example.house_moving_service.modules.claim.repository.ClaimAttachmentRepository;
import com.example.house_moving_service.modules.claim.service.impl.ClaimAttachmentPolicy.Format;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Lưu tệp minh chứng khiếu nại lên nơi lưu trữ và tạo dòng claim_attachments. Kiểm hết mọi file trước khi upload file
 * đầu tiên; file đã upload mà transaction rollback thì bị xóa để không mồ côi.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ClaimAttachmentStorage {

    /** Tối đa số tệp trên một khiếu nại. */
    static final int MAX_ATTACHMENTS = 10;

    private final ClaimAttachmentRepository attachmentRepository;
    private final ClaimAttachmentPolicy policy;
    // Không bắt buộc: chưa cấu hình app.storage.provider thì không có bean, upload báo ERR_FILE_STORAGE
    private final ObjectProvider<FileStorageService> fileStorageService;
    private final StorageProperties storageProperties;

    /** files rỗng / null thì không làm gì. Vượt MAX_ATTACHMENTS (tính cả tệp đã có) → ERR_CLAIM_ATTACHMENT_LIMIT. */
    List<ClaimAttachment> store(Claim claim, List<MultipartFile> files, long existingCount) {
        List<MultipartFile> nonEmpty = files == null ? List.of()
                : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (nonEmpty.isEmpty()) {
            return List.of();
        }
        if (existingCount + nonEmpty.size() > MAX_ATTACHMENTS) {
            throw new AppException(ErrorCode.ERR_CLAIM_ATTACHMENT_LIMIT, MAX_ATTACHMENTS);
        }
        List<Format> formats = nonEmpty.stream()
                .map(f -> policy.resolve(f.getContentType(), f.getOriginalFilename(), f.getSize(), readHeader(f)))
                .toList();
        FileStorageService storage = fileStorageService.getIfAvailable();
        if (storage == null) {
            throw new AppException(ErrorCode.ERR_FILE_STORAGE);
        }

        List<ClaimAttachment> saved = new ArrayList<>();
        for (int i = 0; i < nonEmpty.size(); i++) {
            MultipartFile file = nonEmpty.get(i);
            Format format = formats.get(i);
            String key = "claims/" + claim.getBooking().getId() + "/" + claim.getId() + "/" + UUID.randomUUID()
                    + "." + format.defaultExtension();
            try (InputStream data = file.getInputStream()) {
                storage.upload(key, data, file.getSize(), format.contentType());
            } catch (IOException | StorageException e) {
                log.error("Upload claim attachment failed for claim id: {} key: {}", claim.getId(), key, e);
                throw new AppException(ErrorCode.ERR_FILE_STORAGE);
            }
            runAfterRollback(() -> deleteQuietly(storage, key));
            saved.add(attachmentRepository.save(ClaimAttachment.builder()
                    .claim(claim)
                    .fileUrl(key)
                    .fileType(format.type())
                    .build()));
        }
        return saved;
    }

    ClaimAttachmentResponse toResponse(ClaimAttachment attachment) {
        return ClaimAttachmentResponse.builder()
                .id(attachment.getId())
                .fileType(attachment.getFileType())
                .contentType(policy.contentTypeOfKey(attachment.getFileUrl()).orElse(null))
                .accessUrl(accessUrl(attachment.getFileUrl()))
                .createdAt(attachment.getCreatedAt())
                .build();
    }

    // Chưa cấu hình nơi lưu trữ, hoặc nơi lưu trữ lỗi: vẫn trả danh sách, chỉ thiếu URL xem
    private String accessUrl(String key) {
        FileStorageService storage = fileStorageService.getIfAvailable();
        if (storage == null) {
            return null;
        }
        try {
            return storage.generateAccessUrl(key, Duration.ofMinutes(storageProperties.getUrlTtlMinutes()));
        } catch (StorageException e) {
            log.warn("Cannot generate access URL for key: {}", key, e);
            return null;
        }
    }

    private static byte[] readHeader(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(ClaimAttachmentPolicy.HEADER_LENGTH);
        } catch (IOException e) {
            throw new AppException(ErrorCode.ERR_FILE_STORAGE);
        }
    }

    private static void deleteQuietly(FileStorageService storage, String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException e) {
            log.warn("Cannot delete stored file: {}", key, e);
        }
    }

    private static void runAfterRollback(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    action.run();
                }
            }
        });
    }
}
