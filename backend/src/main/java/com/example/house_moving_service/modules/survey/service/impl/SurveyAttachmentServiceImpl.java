package com.example.house_moving_service.modules.survey.service.impl;

import java.util.Set;
import java.util.EnumSet;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.PhotoCategory;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.common.storage.FileStorageService;
import com.example.house_moving_service.common.storage.StorageException;
import com.example.house_moving_service.common.storage.StorageProperties;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.survey.config.SurveyProperties;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyAttachment;
import com.example.house_moving_service.modules.survey.enums.AttachmentSource;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import com.example.house_moving_service.modules.survey.enums.AttachmentType;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import com.example.house_moving_service.modules.survey.service.impl.SurveyAttachmentPolicy.Format;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class SurveyAttachmentServiceImpl implements SurveyAttachmentService {

    private final BookingSurveyRepository bookingSurveyRepository;
    private final SurveyAttachmentRepository surveyAttachmentRepository;
    private final SurveyAttachmentPolicy attachmentPolicy;
    private final UserLookupService userLookupService;
    private final SurveyItemRepository surveyItemRepository;
    private final BookingWorkflowService bookingWorkflowService;
    // Không bắt buộc: chưa cấu hình app.storage.provider thì không có bean, upload báo ERR_FILE_STORAGE
    private final ObjectProvider<FileStorageService> fileStorageService;
    private final StorageProperties storageProperties;
    private final SurveyProperties surveyProperties;

    // Ai đang thao tác: quyết định điều kiện và nguồn ảnh (source)
    private enum Actor { SURVEYOR, MANAGEMENT, CUSTOMER, CREW }

    private static final Set<SurveyStatus> CUSTOMER_EDITABLE = EnumSet.of(SurveyStatus.PENDING, SurveyStatus.ASSIGNED);
    private static final Set<SurveyMethod> CUSTOMER_UPLOAD_METHODS = EnumSet.of(SurveyMethod.PHOTO, SurveyMethod.VIDEO_CALL);
    private static final int SUBJECT_MAX_LENGTH = 255;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyAttachmentResponse upload(Integer surveyId, MultipartFile file, AttachmentUploadInfo info, Long userId,
                                           boolean isManagement) {
        return doUpload(loadForUpdate(surveyId), file, info, userId, isManagement ? Actor.MANAGEMENT : Actor.SURVEYOR,
                AttachmentStage.SURVEY);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyAttachmentResponse> list(Integer surveyId, Long userId, boolean isManagement) {
        BookingSurvey survey = bookingSurveyRepository.findById(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
        if (!isManagement) {
            requireOwner(survey, userId);
        }
        return toResponses(surveyId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Integer surveyId, Integer attachmentId, Long userId, boolean isManagement) {
        BookingSurvey survey = loadForUpdate(surveyId);
        if (!isManagement) {
            requireOwner(survey, userId);
        }
        doDelete(survey, attachmentId, userId, isManagement ? Actor.MANAGEMENT : Actor.SURVEYOR);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyAttachmentResponse uploadForCustomer(Integer bookingId, Integer surveyId, MultipartFile file,
                                                      AttachmentUploadInfo info, Long userId) {
        requireBookingOwner(bookingId, userId);
        return doUpload(loadOfBookingForUpdate(bookingId, surveyId), file, info, userId, Actor.CUSTOMER, AttachmentStage.SURVEY);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SurveyAttachmentResponse> listForCustomer(Integer bookingId, Integer surveyId, Long userId) {
        requireBookingOwner(bookingId, userId);
        bookingSurveyRepository.findById(surveyId)
                .filter(s -> s.getBooking().getId().equals(bookingId))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
        return toResponses(surveyId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteForCustomer(Integer bookingId, Integer surveyId, Integer attachmentId, Long userId) {
        requireBookingOwner(bookingId, userId);
        doDelete(loadOfBookingForUpdate(bookingId, surveyId), attachmentId, userId, Actor.CUSTOMER);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SurveyAttachmentResponse uploadForCrew(Integer bookingId, MultipartFile file, AttachmentStage stage,
                                                  AttachmentUploadInfo info, Long userId) {
        if (stage != AttachmentStage.PICKUP && stage != AttachmentStage.DROPOFF) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "ảnh của đội vận chuyển chỉ ở giai đoạn PICKUP hoặc DROPOFF");
        }
        Integer surveyId = bookingSurveyRepository.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(bookingId, SurveyStatus.SUBMITTED)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS))
                .getId();
        return doUpload(loadForUpdate(surveyId), file, info, userId, Actor.CREW, stage);
    }

    // Lịch đã khóa dòng: đếm số tệp và lưu trong cùng một lượt, hai lần tải đồng thời không cùng vượt giới hạn
    private SurveyAttachmentResponse doUpload(BookingSurvey survey, MultipartFile file, AttachmentUploadInfo info,
                                              Long userId, Actor actor, AttachmentStage stage) {
        Integer surveyId = survey.getId();
        switch (actor) {
            case MANAGEMENT -> {
                if (survey.getStatus() == SurveyStatus.CANCELLED) {
                    throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
                }
            }
            case SURVEYOR -> {
                requireOwner(survey, userId);
                if (survey.getStatus() != SurveyStatus.ASSIGNED) {
                    throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
                }
            }
            case CREW -> {
                // Lần đã nộp là căn cứ của báo giá khách cọc; ảnh bốc / giao gắn vào đó
                if (survey.getStatus() != SurveyStatus.SUBMITTED) {
                    throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
                }
            }
            case CUSTOMER -> {
                // Khách gửi ảnh cho khảo sát qua ảnh / gọi video; tận nơi thì người khảo sát chụp
                if (!CUSTOMER_EDITABLE.contains(survey.getStatus())
                        || !CUSTOMER_UPLOAD_METHODS.contains(survey.getSurveyMethod())) {
                    throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
                }
            }
        }
        AttachmentUploadInfo meta = info != null ? info : AttachmentUploadInfo.NONE;
        String subject = meta.subject() != null && !meta.subject().isBlank() ? meta.subject().trim() : null;
        if (subject != null && subject.length() > SUBJECT_MAX_LENGTH) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "mô tả ảnh tối đa " + SUBJECT_MAX_LENGTH + " ký tự");
        }
        SurveyItem item = meta.surveyItemId() == null ? null
                : surveyItemRepository.findByIdAndSurveyId(meta.surveyItemId(), surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_ITEM_NOT_FOUND, meta.surveyItemId()));

        Format format = attachmentPolicy.resolve(file.getContentType(), file.getOriginalFilename(), file.getSize(), readHeader(file));
        ensureWithinLimits(surveyId, format.type());
        FileStorageService storage = requireStorage();

        String key = "surveys/" + survey.getBooking().getId() + "/" + surveyId + "/" + UUID.randomUUID() + "." + format.defaultExtension();
        try (InputStream data = file.getInputStream()) {
            storage.upload(key, data, file.getSize(), format.contentType());
        } catch (IOException | StorageException e) {
            log.error("Upload attachment failed for survey id: {} key: {}", surveyId, key, e);
            throw new AppException(ErrorCode.ERR_FILE_STORAGE);
        }
        // File đã lên nơi lưu trữ trước DB: nếu transaction rollback thì xóa file vừa upload để không mồ côi
        runAfterRollback(() -> deleteQuietly(storage, key));

        SurveyAttachment saved = surveyAttachmentRepository.saveAndFlush(SurveyAttachment.builder()
                .survey(survey)
                .surveyItem(item)
                .fileUrl(key)
                .fileType(format.type())
                .category(meta.category() != null ? meta.category() : PhotoCategory.OTHER)
                .stage(stage)
                .subject(subject)
                // Người khảo sát / Điều phối tải (kể cả lưu giúp ảnh khách gửi qua kênh khác) là SURVEYOR
                .source(switch (actor) {
                    case CUSTOMER -> AttachmentSource.CUSTOMER;
                    case CREW -> AttachmentSource.CREW;
                    default -> AttachmentSource.SURVEYOR;
                })
                .uploadedBy(userLookupService.getUserReference(userId))
                .build());

        log.info("Uploaded attachment id: {} ({}, {}) to survey id: {} by user id: {}",
                saved.getId(), format.type(), saved.getSource(), surveyId, userId);
        return toResponse(saved, userId, new HashMap<>());
    }

    private void doDelete(BookingSurvey survey, Integer attachmentId, Long userId, Actor actor) {
        Integer surveyId = survey.getId();
        // Đã nộp (kể cả sau đó khảo sát lại: lần cũ giữ SUBMITTED) thì tệp là căn cứ của kết quả đó
        if (survey.getStatus() == SurveyStatus.SUBMITTED) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        if (actor == Actor.CUSTOMER && !CUSTOMER_EDITABLE.contains(survey.getStatus())) {
            throw new AppException(ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        SurveyAttachment attachment = surveyAttachmentRepository.findByIdAndSurveyId(attachmentId, surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_ATTACHMENT_NOT_FOUND, attachmentId));
        // Người khảo sát và khách chỉ xóa tệp do chính mình tải
        if (actor != Actor.MANAGEMENT && !userId.equals(uploaderId(attachment))) {
            throw new AppException(actor == Actor.CUSTOMER ? ErrorCode.ERR_BOOKING_FORBIDDEN : ErrorCode.ERR_SURVEY_FORBIDDEN);
        }

        String key = attachment.getFileUrl();
        surveyAttachmentRepository.delete(attachment);
        // Xóa file sau commit: DB rollback thì file vẫn còn, không có dòng nào trỏ tới file đã mất
        FileStorageService storage = fileStorageService.getIfAvailable();
        if (storage != null) {
            runAfterCommit(() -> deleteQuietly(storage, key));
        }
        log.info("Deleted attachment id: {} of survey id: {} by user id: {}", attachmentId, surveyId, userId);
    }

    private List<SurveyAttachmentResponse> toResponses(Integer surveyId) {
        // Một lịch có tới vài chục tệp nhưng thường chỉ vài người tải lên: tra tên mỗi người một lần
        Map<Long, String> uploaderNames = new HashMap<>();
        return surveyAttachmentRepository.findAllBySurveyIdOrderByCreatedAtAsc(surveyId).stream()
                .map(attachment -> toResponse(attachment, uploaderId(attachment), uploaderNames))
                .toList();
    }

    private void requireBookingOwner(Integer bookingId, Long userId) {
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        if (booking.customerUserId() == null || !booking.customerUserId().equals(userId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
    }

    private BookingSurvey loadOfBookingForUpdate(Integer bookingId, Integer surveyId) {
        return bookingSurveyRepository.findByIdForUpdate(surveyId)
                .filter(s -> s.getBooking().getId().equals(bookingId))
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
    }

    private BookingSurvey loadForUpdate(Integer surveyId) {
        return bookingSurveyRepository.findByIdForUpdate(surveyId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_SURVEY_NOT_FOUND, surveyId));
    }

    private void requireOwner(BookingSurvey survey, Long userId) {
        if (survey.getSurveyorUserId() == null || !survey.getSurveyorUserId().equals(userId)) {
            throw new AppException(ErrorCode.ERR_SURVEY_FORBIDDEN);
        }
    }

    private void ensureWithinLimits(Integer surveyId, AttachmentType type) {
        if (surveyAttachmentRepository.countBySurveyId(surveyId) >= surveyProperties.getMaxAttachments()) {
            throw new AppException(ErrorCode.ERR_SURVEY_ATTACHMENT_LIMIT, "tối đa " + surveyProperties.getMaxAttachments() + " tệp");
        }
        if (type == AttachmentType.VIDEO
                && surveyAttachmentRepository.countBySurveyIdAndFileType(surveyId, AttachmentType.VIDEO)
                >= surveyProperties.getMaxVideoAttachments()) {
            throw new AppException(ErrorCode.ERR_SURVEY_ATTACHMENT_LIMIT, "tối đa " + surveyProperties.getMaxVideoAttachments() + " video");
        }
    }

    private FileStorageService requireStorage() {
        FileStorageService storage = fileStorageService.getIfAvailable();
        if (storage == null) {
            log.error("No file storage configured (app.storage.provider is empty)");
            throw new AppException(ErrorCode.ERR_FILE_STORAGE);
        }
        return storage;
    }

    private static byte[] readHeader(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(SurveyAttachmentPolicy.HEADER_LENGTH);
        } catch (IOException e) {
            throw new AppException(ErrorCode.ERR_FILE_STORAGE);
        }
    }

    private SurveyAttachmentResponse toResponse(SurveyAttachment attachment, Long uploaderId, Map<Long, String> uploaderNames) {
        String uploaderName = uploaderId == null ? null : uploaderNames.computeIfAbsent(uploaderId,
                id -> surveyAttachmentRepository.findUserFullName(id).orElse(null));
        return SurveyAttachmentResponse.builder()
                .id(attachment.getId())
                .fileType(attachment.getFileType())
                .contentType(attachmentPolicy.contentTypeOfKey(attachment.getFileUrl()).orElse(null))
                .category(attachment.getCategory())
                .stage(attachment.getStage())
                .subject(attachment.getSubject())
                .source(attachment.getSource())
                .surveyItemId(attachment.getSurveyItem() != null ? attachment.getSurveyItem().getId() : null)
                .accessUrl(accessUrl(attachment.getFileUrl()))
                .uploadedById(uploaderId)
                .uploadedByName(uploaderName)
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

    private static Long uploaderId(SurveyAttachment attachment) {
        return attachment.getUploadedBy() != null ? attachment.getUploadedBy().getId() : null;
    }

    private static void deleteQuietly(FileStorageService storage, String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException e) {
            // File mồ côi trên nơi lưu trữ: vô hại (không dòng DB nào trỏ tới), chỉ ghi log để dọn sau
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

    private static void runAfterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
