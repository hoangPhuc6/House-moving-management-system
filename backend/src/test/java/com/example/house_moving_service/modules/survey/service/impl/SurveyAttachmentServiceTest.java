package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.enums.PhotoCategory;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.common.storage.FileStorageService;
import com.example.house_moving_service.common.storage.StorageException;
import com.example.house_moving_service.common.storage.StorageProperties;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.survey.config.SurveyProperties;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyAttachment;
import com.example.house_moving_service.modules.survey.enums.AttachmentSource;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import com.example.house_moving_service.modules.survey.enums.AttachmentType;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyAttachmentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurveyAttachmentServiceTest {

    private static final int SURVEY_ID = 40;
    private static final int BOOKING_ID = 7;
    private static final long MOVER_ID = 8L;
    private static final long OTHER_MOVER_ID = 9L;
    private static final long DISPATCHER_ID = 3L;

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private SurveyAttachmentRepository surveyAttachmentRepository;
    @Mock
    private UserLookupService userLookupService;
    @Mock
    private SurveyItemRepository surveyItemRepository;
    @Mock
    private BookingWorkflowService bookingWorkflowService;
    @Mock
    private ObjectProvider<FileStorageService> storageProvider;
    @Mock
    private FileStorageService storage;

    private SurveyProperties surveyProperties;
    private SurveyAttachmentServiceImpl service;

    @BeforeEach
    void setUp() {
        surveyProperties = new SurveyProperties();
        service = new SurveyAttachmentServiceImpl(bookingSurveyRepository, surveyAttachmentRepository,
                new SurveyAttachmentPolicy(), userLookupService, surveyItemRepository, bookingWorkflowService, storageProvider,
                new StorageProperties(), surveyProperties);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private BookingSurvey givenSurvey(SurveyStatus status, Long staffId) {
        BookingSurvey survey = BookingSurvey.builder()
                .id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .surveyMethod(SurveyMethod.ON_SITE).status(status)
                .surveyStaffId(staffId != null ? 100 + (int) (long) staffId : null).surveyorUserId(staffId)
                .build();
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey));
        return survey;
    }

    private static MockMultipartFile file(String name, String contentType, byte[] header) {
        byte[] content = Arrays.copyOf(header, 1024);
        return new MockMultipartFile("file", name, contentType, content);
    }

    private static MockMultipartFile jpeg() {
        return file("phong_khach.jpg", "image/jpeg", SurveyAttachmentPolicyTest.JPEG);
    }

    private static MockMultipartFile mp4() {
        return file("quay_nha.mp4", "video/mp4", SurveyAttachmentPolicyTest.MP4);
    }

    private void givenSaveSucceeds() {
        when(userLookupService.getUserReference(anyLong())).thenAnswer(inv -> User.builder().id(inv.getArgument(0)).build());
        when(surveyAttachmentRepository.saveAndFlush(any(SurveyAttachment.class))).thenAnswer(inv -> {
            SurveyAttachment a = inv.getArgument(0);
            a.setId(100);
            a.setCreatedAt(LocalDateTime.of(2026, 11, 2, 9, 0));
            return a;
        });
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", expected);
    }

    // ---------- upload ----------

    @Test
    @DisplayName("MOVER upload ảnh hợp lệ khi IN_PROGRESS → lưu file với key surveys/{booking}/{survey}/{uuid}.jpg, fileType IMAGE")
    void testUpload_MoverImage() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(storage.generateAccessUrl(anyString(), any(Duration.class))).thenReturn("http://minio/signed");
        when(surveyAttachmentRepository.findUserFullName(MOVER_ID)).thenReturn(Optional.of("Trần Mover"));
        givenSaveSucceeds();

        SurveyAttachmentResponse result = service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false);

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(storage).upload(key.capture(), any(), eq(1024L), eq("image/jpeg"));
        assertThat(key.getValue()).matches("surveys/7/40/[0-9a-f-]{36}\\.jpg");
        ArgumentCaptor<SurveyAttachment> saved = ArgumentCaptor.forClass(SurveyAttachment.class);
        verify(surveyAttachmentRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getFileUrl()).isEqualTo(key.getValue());
        assertThat(saved.getValue().getFileType()).isEqualTo(AttachmentType.IMAGE);
        assertThat(saved.getValue().getSource()).isEqualTo(AttachmentSource.SURVEYOR);
        assertThat(saved.getValue().getStage()).isEqualTo(AttachmentStage.SURVEY);
        assertThat(result.getContentType()).isEqualTo("image/jpeg");
        assertThat(result.getSource()).isEqualTo(AttachmentSource.SURVEYOR);
        assertThat(result.getAccessUrl()).isEqualTo("http://minio/signed");
        assertThat(result.getUploadedByName()).isEqualTo("Trần Mover");
    }

    @Test
    @DisplayName("Quản lý upload cho lịch đã COMPLETED → được (bổ sung ảnh khách gửi)")
    void testUpload_ManagementOnCompleted() {
        givenSurvey(SurveyStatus.SUBMITTED, MOVER_ID);
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        givenSaveSucceeds();

        service.upload(SURVEY_ID, file("phong_khach.png", "image/png", SurveyAttachmentPolicyTest.PNG), AttachmentUploadInfo.NONE, DISPATCHER_ID, true);

        verify(storage).upload(anyString(), any(), anyLong(), eq("image/png"));
    }

    @Test
    @DisplayName("Quản lý upload cho lịch CANCELLED → ERR_SURVEY_INVALID_STATUS")
    void testUpload_ManagementOnCancelled() {
        givenSurvey(SurveyStatus.CANCELLED, MOVER_ID);

        assertError(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, DISPATCHER_ID, true), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("MOVER upload khi lịch PENDING / SUBMITTED → ERR_SURVEY_INVALID_STATUS; lịch người khác → ERR_SURVEY_FORBIDDEN")
    void testUpload_MoverRules() {
        givenSurvey(SurveyStatus.PENDING, MOVER_ID);
        assertError(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false), ErrorCode.ERR_SURVEY_INVALID_STATUS);

        givenSurvey(SurveyStatus.SUBMITTED, MOVER_ID);
        assertError(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false), ErrorCode.ERR_SURVEY_INVALID_STATUS);

        givenSurvey(SurveyStatus.ASSIGNED, OTHER_MOVER_ID);
        assertError(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false), ErrorCode.ERR_SURVEY_FORBIDDEN);

        verifyNoInteractions(storage, surveyAttachmentRepository);
    }

    @Test
    @DisplayName("File .exe đổi tên .jpg → ERR_FILE_INVALID_TYPE, không lên nơi lưu trữ")
    void testUpload_RenamedExecutable() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);

        assertError(() -> service.upload(SURVEY_ID, file("anh.jpg", "image/jpeg", SurveyAttachmentPolicyTest.EXE), AttachmentUploadInfo.NONE, MOVER_ID, false),
                ErrorCode.ERR_FILE_INVALID_TYPE);
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("Đã có 50 tệp → ERR_SURVEY_ATTACHMENT_LIMIT ('tối đa 50 tệp')")
    void testUpload_TotalLimit() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(surveyAttachmentRepository.countBySurveyId(SURVEY_ID)).thenReturn(50L);

        assertThatThrownBy(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_ATTACHMENT_LIMIT)
                .hasMessageContaining("tối đa 50 tệp");
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("Đã có 5 video → thêm video bị chặn ('tối đa 5 video'), nhưng thêm ảnh vẫn được")
    void testUpload_VideoLimit() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(surveyAttachmentRepository.countBySurveyId(SURVEY_ID)).thenReturn(12L);
        when(surveyAttachmentRepository.countBySurveyIdAndFileType(SURVEY_ID, AttachmentType.VIDEO)).thenReturn(5L);

        assertThatThrownBy(() -> service.upload(SURVEY_ID, mp4(), AttachmentUploadInfo.NONE, MOVER_ID, false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ERR_SURVEY_ATTACHMENT_LIMIT)
                .hasMessageContaining("tối đa 5 video");

        when(storageProvider.getIfAvailable()).thenReturn(storage);
        givenSaveSucceeds();
        service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false);
        verify(storage, times(1)).upload(anyString(), any(), anyLong(), eq("image/jpeg"));
    }

    @Test
    @DisplayName("Giới hạn đọc từ cấu hình: max-attachments = 3 → đã có 3 tệp thì bị chặn")
    void testUpload_LimitFromConfig() {
        surveyProperties.setMaxAttachments(3);
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(surveyAttachmentRepository.countBySurveyId(SURVEY_ID)).thenReturn(3L);

        assertError(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false), ErrorCode.ERR_SURVEY_ATTACHMENT_LIMIT);
    }

    @Test
    @DisplayName("Chưa cấu hình nơi lưu trữ → ERR_FILE_STORAGE; nơi lưu trữ lỗi → ERR_FILE_STORAGE, không lưu DB")
    void testUpload_StorageMissingOrFailing() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(storageProvider.getIfAvailable()).thenReturn(null);
        assertError(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false), ErrorCode.ERR_FILE_STORAGE);

        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(storage.upload(anyString(), any(), anyLong(), anyString())).thenThrow(new StorageException("down", null));
        assertError(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false), ErrorCode.ERR_FILE_STORAGE);

        verify(surveyAttachmentRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("DB lỗi sau khi file đã lên nơi lưu trữ → transaction rollback thì file vừa upload bị xóa")
    void testUpload_DbFails_FileDeletedOnRollback() {
        TransactionSynchronizationManager.initSynchronization();
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(userLookupService.getUserReference(MOVER_ID)).thenReturn(User.builder().id(MOVER_ID).build());
        when(surveyAttachmentRepository.saveAndFlush(any())).thenThrow(new RuntimeException("DB down"));

        assertThatThrownBy(() -> service.upload(SURVEY_ID, jpeg(), AttachmentUploadInfo.NONE, MOVER_ID, false)).hasMessage("DB down");
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(storage).upload(key.capture(), any(), anyLong(), anyString());
        verify(storage, never()).delete(anyString());

        // Giả lập transaction kết thúc bằng rollback
        List<TransactionSynchronization> callbacks = TransactionSynchronizationManager.getSynchronizations();
        callbacks.forEach(c -> c.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(storage).delete(key.getValue());
    }

    // ---------- list ----------

    @Test
    @DisplayName("list: quản lý xem mọi lịch; tên người tải lên tra mỗi người một lần; chưa cấu hình lưu trữ → accessUrl null")
    void testList_ManagementWithoutStorage() {
        BookingSurvey survey = BookingSurvey.builder().id(SURVEY_ID).surveyStaffId(108).surveyorUserId(MOVER_ID).build();
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(survey));
        User mover = User.builder().id(MOVER_ID).build();
        when(surveyAttachmentRepository.findAllBySurveyIdOrderByCreatedAtAsc(SURVEY_ID)).thenReturn(List.of(
                SurveyAttachment.builder().id(1).fileUrl("surveys/7/40/a.jpg").fileType(AttachmentType.IMAGE).uploadedBy(mover).build(),
                SurveyAttachment.builder().id(2).fileUrl("surveys/7/40/b.mp4").fileType(AttachmentType.VIDEO).uploadedBy(mover).build()));
        when(surveyAttachmentRepository.findUserFullName(MOVER_ID)).thenReturn(Optional.of("Trần Mover"));
        when(storageProvider.getIfAvailable()).thenReturn(null);

        List<SurveyAttachmentResponse> result = service.list(SURVEY_ID, DISPATCHER_ID, true);

        assertThat(result).extracting(SurveyAttachmentResponse::getContentType).containsExactly("image/jpeg", "video/mp4");
        assertThat(result).allSatisfy(r -> assertThat(r.getAccessUrl()).isNull());
        assertThat(result).allSatisfy(r -> assertThat(r.getUploadedByName()).isEqualTo("Trần Mover"));
        verify(surveyAttachmentRepository, times(1)).findUserFullName(MOVER_ID);
    }

    @Test
    @DisplayName("list: MOVER xem lịch của người khác → ERR_SURVEY_FORBIDDEN")
    void testList_MoverNotOwner() {
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(
                BookingSurvey.builder().id(SURVEY_ID).surveyStaffId(109).surveyorUserId(OTHER_MOVER_ID).build()));

        assertError(() -> service.list(SURVEY_ID, MOVER_ID, false), ErrorCode.ERR_SURVEY_FORBIDDEN);
    }

    // ---------- delete ----------

    private SurveyAttachment givenAttachment(long uploaderId) {
        SurveyAttachment attachment = SurveyAttachment.builder().id(100).fileUrl("surveys/7/40/a.jpg")
                .fileType(AttachmentType.IMAGE).uploadedBy(User.builder().id(uploaderId).build()).build();
        when(surveyAttachmentRepository.findByIdAndSurveyId(100, SURVEY_ID)).thenReturn(Optional.of(attachment));
        return attachment;
    }

    @Test
    @DisplayName("delete: MOVER xóa tệp của mình khi IN_PROGRESS → xóa DB, file chỉ bị xóa sau khi commit")
    void testDelete_MoverOwnFile_FileDeletedAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        SurveyAttachment attachment = givenAttachment(MOVER_ID);
        when(storageProvider.getIfAvailable()).thenReturn(storage);

        service.delete(SURVEY_ID, 100, MOVER_ID, false);

        verify(surveyAttachmentRepository).delete(attachment);
        verify(storage, never()).delete(anyString());
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(storage).delete("surveys/7/40/a.jpg");
    }

    @Test
    @DisplayName("delete: xóa file sau commit bị lỗi → chỉ ghi log, không ném lỗi")
    void testDelete_StorageFailsAfterCommit_Swallowed() {
        TransactionSynchronizationManager.initSynchronization();
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        givenAttachment(MOVER_ID);
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        doThrow(new StorageException("down", null)).when(storage).delete(anyString());

        service.delete(SURVEY_ID, 100, MOVER_ID, false);

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(storage).delete("surveys/7/40/a.jpg");
    }

    @Test
    @DisplayName("delete: MOVER xóa tệp người khác tải lên → ERR_SURVEY_FORBIDDEN; quản lý xóa được")
    void testDelete_OtherUploader() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        SurveyAttachment attachment = givenAttachment(DISPATCHER_ID);
        assertError(() -> service.delete(SURVEY_ID, 100, MOVER_ID, false), ErrorCode.ERR_SURVEY_FORBIDDEN);

        service.delete(SURVEY_ID, 100, DISPATCHER_ID, true);
        verify(surveyAttachmentRepository).delete(attachment);
    }

    @Test
    @DisplayName("delete: lịch đã nộp (SUBMITTED, kể cả lần cũ đã khảo sát lại) → không ai xóa được")
    void testDelete_CompletedOrOnceCompleted() {
        givenSurvey(SurveyStatus.SUBMITTED, MOVER_ID);
        assertError(() -> service.delete(SURVEY_ID, 100, DISPATCHER_ID, true), ErrorCode.ERR_SURVEY_INVALID_STATUS);

        verify(surveyAttachmentRepository, never()).delete(any());
    }

    @Test
    @DisplayName("delete: tệp không thuộc lịch này → ERR_SURVEY_ATTACHMENT_NOT_FOUND")
    void testDelete_NotFound() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(surveyAttachmentRepository.findByIdAndSurveyId(999, SURVEY_ID)).thenReturn(Optional.empty());

        assertError(() -> service.delete(SURVEY_ID, 999, DISPATCHER_ID, true), ErrorCode.ERR_SURVEY_ATTACHMENT_NOT_FOUND);
    }

    // ---------- Loại ảnh, mô tả, gắn món đồ ----------

    @Test
    @DisplayName("upload kèm loại ảnh, mô tả (trim), món đồ của lịch → lưu đủ; response có surveyItemId")
    void testUpload_WithInfo() {
        BookingSurvey survey = givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        SurveyItem fridge = SurveyItem.builder().id(5).survey(survey).itemName("Tủ lạnh").build();
        when(surveyItemRepository.findByIdAndSurveyId(5, SURVEY_ID)).thenReturn(Optional.of(fridge));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        givenSaveSucceeds();

        SurveyAttachmentResponse result = service.upload(SURVEY_ID, jpeg(),
                new AttachmentUploadInfo(PhotoCategory.BIG, "  Tủ lạnh - mặt trước  ", 5), MOVER_ID, false);

        ArgumentCaptor<SurveyAttachment> saved = ArgumentCaptor.forClass(SurveyAttachment.class);
        verify(surveyAttachmentRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getCategory()).isEqualTo(PhotoCategory.BIG);
        assertThat(saved.getValue().getSubject()).isEqualTo("Tủ lạnh - mặt trước");
        assertThat(saved.getValue().getSurveyItem()).isSameAs(fridge);
        assertThat(result.getSurveyItemId()).isEqualTo(5);
        assertThat(result.getCategory()).isEqualTo(PhotoCategory.BIG);
    }

    @Test
    @DisplayName("upload không kèm thông tin → loại ảnh OTHER, không mô tả, ảnh chung")
    void testUpload_DefaultInfo() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        givenSaveSucceeds();

        service.upload(SURVEY_ID, jpeg(), null, MOVER_ID, false);

        ArgumentCaptor<SurveyAttachment> saved = ArgumentCaptor.forClass(SurveyAttachment.class);
        verify(surveyAttachmentRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getCategory()).isEqualTo(PhotoCategory.OTHER);
        assertThat(saved.getValue().getSubject()).isNull();
        assertThat(saved.getValue().getSurveyItem()).isNull();
    }

    @Test
    @DisplayName("upload gắn món đồ không thuộc lịch → ERR_SURVEY_ITEM_NOT_FOUND; mô tả quá 255 ký tự → ERR_INVALID_INPUT; không lưu file")
    void testUpload_InvalidInfo() {
        givenSurvey(SurveyStatus.ASSIGNED, MOVER_ID);
        when(surveyItemRepository.findByIdAndSurveyId(99, SURVEY_ID)).thenReturn(Optional.empty());

        assertError(() -> service.upload(SURVEY_ID, jpeg(), new AttachmentUploadInfo(null, null, 99), MOVER_ID, false),
                ErrorCode.ERR_SURVEY_ITEM_NOT_FOUND);
        assertError(() -> service.upload(SURVEY_ID, jpeg(), new AttachmentUploadInfo(null, "a".repeat(256), null), MOVER_ID, false),
                ErrorCode.ERR_INVALID_INPUT);
        verifyNoInteractions(storageProvider);
        verify(surveyAttachmentRepository, never()).saveAndFlush(any());
    }

    // ---------- Khách ----------

    private static final long CUSTOMER_ID = 21L;
    private static final long OTHER_CUSTOMER_ID = 22L;

    private void givenBookingOwnedBy(long customerUserId) {
        when(bookingWorkflowService.getSnapshot(BOOKING_ID))
                .thenReturn(BookingSnapshot.builder().id(BOOKING_ID).customerUserId(customerUserId).build());
    }

    private BookingSurvey givenCustomerSurvey(SurveyStatus status, SurveyMethod method) {
        BookingSurvey survey = BookingSurvey.builder()
                .id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .surveyMethod(method).status(status).build();
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(survey));
        return survey;
    }

    @Test
    @DisplayName("Khách tải ảnh cho khảo sát qua ảnh / gọi video khi PENDING, ASSIGNED → source CUSTOMER, stage SURVEY")
    void testCustomerUpload_Photo() {
        givenBookingOwnedBy(CUSTOMER_ID);
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        givenSaveSucceeds();
        for (SurveyMethod method : new SurveyMethod[]{SurveyMethod.PHOTO, SurveyMethod.VIDEO_CALL}) {
            for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.PENDING, SurveyStatus.ASSIGNED}) {
                givenCustomerSurvey(status, method);

                SurveyAttachmentResponse result = service.uploadForCustomer(BOOKING_ID, SURVEY_ID, jpeg(),
                        new AttachmentUploadInfo(PhotoCategory.ROOMS, "Phòng khách", null), CUSTOMER_ID);

                assertThat(result.getSource()).isEqualTo(AttachmentSource.CUSTOMER);
                assertThat(result.getStage()).isEqualTo(AttachmentStage.SURVEY);
                assertThat(result.getCategory()).isEqualTo(PhotoCategory.ROOMS);
            }
        }
        verify(surveyAttachmentRepository, times(4)).saveAndFlush(any());
    }

    @Test
    @DisplayName("Khách tải ảnh: khảo sát tận nơi, hoặc đã nộp / đã hủy → ERR_SURVEY_INVALID_STATUS, không lưu file")
    void testCustomerUpload_NotAllowed() {
        givenBookingOwnedBy(CUSTOMER_ID);
        givenCustomerSurvey(SurveyStatus.PENDING, SurveyMethod.ON_SITE);
        assertError(() -> service.uploadForCustomer(BOOKING_ID, SURVEY_ID, jpeg(), null, CUSTOMER_ID),
                ErrorCode.ERR_SURVEY_INVALID_STATUS);
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.SUBMITTED, SurveyStatus.CANCELLED}) {
            givenCustomerSurvey(status, SurveyMethod.PHOTO);
            assertError(() -> service.uploadForCustomer(BOOKING_ID, SURVEY_ID, jpeg(), null, CUSTOMER_ID),
                    ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verifyNoInteractions(storageProvider);
    }

    @Test
    @DisplayName("Khách: đơn của người khác → ERR_BOOKING_FORBIDDEN (không đọc khảo sát); khảo sát thuộc đơn khác → ERR_SURVEY_NOT_FOUND")
    void testCustomer_NotOwnerOrOtherBooking() {
        givenBookingOwnedBy(CUSTOMER_ID);
        assertError(() -> service.uploadForCustomer(BOOKING_ID, SURVEY_ID, jpeg(), null, OTHER_CUSTOMER_ID),
                ErrorCode.ERR_BOOKING_FORBIDDEN);
        assertError(() -> service.listForCustomer(BOOKING_ID, SURVEY_ID, OTHER_CUSTOMER_ID), ErrorCode.ERR_BOOKING_FORBIDDEN);
        verifyNoInteractions(bookingSurveyRepository);

        BookingSurvey ofOtherBooking = BookingSurvey.builder().id(SURVEY_ID).booking(Booking.builder().id(99).build())
                .surveyMethod(SurveyMethod.PHOTO).status(SurveyStatus.PENDING).build();
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(ofOtherBooking));
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(ofOtherBooking));
        assertError(() -> service.uploadForCustomer(BOOKING_ID, SURVEY_ID, jpeg(), null, CUSTOMER_ID),
                ErrorCode.ERR_SURVEY_NOT_FOUND);
        assertError(() -> service.listForCustomer(BOOKING_ID, SURVEY_ID, CUSTOMER_ID), ErrorCode.ERR_SURVEY_NOT_FOUND);
    }

    @Test
    @DisplayName("Khách xem mọi ảnh của khảo sát đơn mình (cả ảnh người khảo sát chụp); tên người tải đọc từ users")
    void testCustomerList() {
        givenBookingOwnedBy(CUSTOMER_ID);
        BookingSurvey survey = BookingSurvey.builder().id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build()).build();
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(survey));
        when(surveyAttachmentRepository.findAllBySurveyIdOrderByCreatedAtAsc(SURVEY_ID)).thenReturn(List.of(
                SurveyAttachment.builder().id(1).fileUrl("surveys/7/40/a.jpg").source(AttachmentSource.CUSTOMER)
                        .uploadedBy(User.builder().id(CUSTOMER_ID).build()).build(),
                SurveyAttachment.builder().id(2).fileUrl("surveys/7/40/b.jpg").source(AttachmentSource.SURVEYOR)
                        .uploadedBy(User.builder().id(MOVER_ID).build()).build()));
        when(surveyAttachmentRepository.findUserFullName(CUSTOMER_ID)).thenReturn(Optional.of("Nguyễn Thị Lan"));
        when(surveyAttachmentRepository.findUserFullName(MOVER_ID)).thenReturn(Optional.of("Trần Mover"));

        List<SurveyAttachmentResponse> result = service.listForCustomer(BOOKING_ID, SURVEY_ID, CUSTOMER_ID);

        assertThat(result).extracting(SurveyAttachmentResponse::getUploadedByName).containsExactly("Nguyễn Thị Lan", "Trần Mover");
        assertThat(result).extracting(SurveyAttachmentResponse::getSource)
                .containsExactly(AttachmentSource.CUSTOMER, AttachmentSource.SURVEYOR);
    }

    @Test
    @DisplayName("Khách xóa tệp mình tải khi PENDING → được; tệp người khảo sát tải → ERR_BOOKING_FORBIDDEN; đã ASSIGNED vẫn xóa được tệp của mình")
    void testCustomerDelete() {
        givenBookingOwnedBy(CUSTOMER_ID);
        givenCustomerSurvey(SurveyStatus.PENDING, SurveyMethod.PHOTO);
        SurveyAttachment own = SurveyAttachment.builder().id(1).fileUrl("surveys/7/40/a.jpg")
                .uploadedBy(User.builder().id(CUSTOMER_ID).build()).build();
        SurveyAttachment bySurveyor = SurveyAttachment.builder().id(2).fileUrl("surveys/7/40/b.jpg")
                .uploadedBy(User.builder().id(MOVER_ID).build()).build();
        when(surveyAttachmentRepository.findByIdAndSurveyId(1, SURVEY_ID)).thenReturn(Optional.of(own));
        when(surveyAttachmentRepository.findByIdAndSurveyId(2, SURVEY_ID)).thenReturn(Optional.of(bySurveyor));

        service.deleteForCustomer(BOOKING_ID, SURVEY_ID, 1, CUSTOMER_ID);
        assertError(() -> service.deleteForCustomer(BOOKING_ID, SURVEY_ID, 2, CUSTOMER_ID), ErrorCode.ERR_BOOKING_FORBIDDEN);

        verify(surveyAttachmentRepository).delete(own);
        verify(surveyAttachmentRepository, never()).delete(bySurveyor);
    }

    @Test
    @DisplayName("Khách xóa khi khảo sát đã nộp / đã hủy → ERR_SURVEY_INVALID_STATUS")
    void testCustomerDelete_Locked() {
        givenBookingOwnedBy(CUSTOMER_ID);
        for (SurveyStatus status : new SurveyStatus[]{SurveyStatus.SUBMITTED, SurveyStatus.CANCELLED}) {
            givenCustomerSurvey(status, SurveyMethod.PHOTO);
            assertError(() -> service.deleteForCustomer(BOOKING_ID, SURVEY_ID, 1, CUSTOMER_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        }
        verify(surveyAttachmentRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Người khảo sát được phân xem được cả ảnh khách gửi trước lúc phân")
    void testSurveyorSeesCustomerPhotos() {
        BookingSurvey survey = BookingSurvey.builder().id(SURVEY_ID).surveyStaffId(108).surveyorUserId(MOVER_ID).build();
        when(bookingSurveyRepository.findById(SURVEY_ID)).thenReturn(Optional.of(survey));
        when(surveyAttachmentRepository.findAllBySurveyIdOrderByCreatedAtAsc(SURVEY_ID)).thenReturn(List.of(
                SurveyAttachment.builder().id(1).fileUrl("surveys/7/40/a.jpg").source(AttachmentSource.CUSTOMER)
                        .uploadedBy(User.builder().id(CUSTOMER_ID).build()).build()));

        assertThat(service.list(SURVEY_ID, MOVER_ID, false)).extracting(SurveyAttachmentResponse::getSource)
                .containsExactly(AttachmentSource.CUSTOMER);
    }

    // ---------- Đội vận chuyển ----------

    private void givenLatestSubmitted(SurveyStatus lockedStatus) {
        BookingSurvey found = BookingSurvey.builder().id(SURVEY_ID).build();
        when(bookingSurveyRepository.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(BOOKING_ID, SurveyStatus.SUBMITTED))
                .thenReturn(Optional.of(found));
        BookingSurvey locked = BookingSurvey.builder().id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .surveyMethod(SurveyMethod.ON_SITE).status(lockedStatus).build();
        when(bookingSurveyRepository.findByIdForUpdate(SURVEY_ID)).thenReturn(Optional.of(locked));
    }

    @Test
    @DisplayName("Đội vận chuyển tải ảnh PICKUP / DROPOFF vào lần đã nộp gần nhất → source CREW, đúng giai đoạn")
    void testCrewUpload() {
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        givenSaveSucceeds();
        for (AttachmentStage stage : new AttachmentStage[]{AttachmentStage.PICKUP, AttachmentStage.DROPOFF}) {
            givenLatestSubmitted(SurveyStatus.SUBMITTED);

            SurveyAttachmentResponse result = service.uploadForCrew(BOOKING_ID, jpeg(), stage, null, 9L);

            assertThat(result.getSource()).isEqualTo(AttachmentSource.CREW);
            assertThat(result.getStage()).isEqualTo(stage);
        }
    }

    @Test
    @DisplayName("Đội vận chuyển: stage SURVEY → ERR_INVALID_INPUT; đơn chưa có lần đã nộp → ERR_SURVEY_INVALID_STATUS")
    void testCrewUpload_Invalid() {
        assertError(() -> service.uploadForCrew(BOOKING_ID, jpeg(), AttachmentStage.SURVEY, null, 9L), ErrorCode.ERR_INVALID_INPUT);

        when(bookingSurveyRepository.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(BOOKING_ID, SurveyStatus.SUBMITTED))
                .thenReturn(Optional.empty());
        assertError(() -> service.uploadForCrew(BOOKING_ID, jpeg(), AttachmentStage.PICKUP, null, 9L),
                ErrorCode.ERR_SURVEY_INVALID_STATUS);
        verifyNoInteractions(storageProvider);
    }

    @Test
    @DisplayName("Đội vận chuyển: lần vừa bị khảo sát lại (không còn SUBMITTED lúc khóa) → ERR_SURVEY_INVALID_STATUS")
    void testCrewUpload_ChangedBeforeLock() {
        givenLatestSubmitted(SurveyStatus.CANCELLED);

        assertError(() -> service.uploadForCrew(BOOKING_ID, jpeg(), AttachmentStage.DROPOFF, null, 9L),
                ErrorCode.ERR_SURVEY_INVALID_STATUS);
        verifyNoInteractions(storageProvider);
    }
}
