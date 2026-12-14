package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.survey.dto.request.AttachmentUploadInfo;
import com.example.house_moving_service.modules.survey.dto.request.SurveyItemRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyAttachmentResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.mapper.SurveyMapper;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.example.house_moving_service.modules.survey.repository.SurveyItemRepository;
import com.example.house_moving_service.modules.survey.service.SurveyAttachmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SurveyCrewServiceImplTest {

    private static final int BOOKING_ID = 7;
    private static final int SURVEY_ID = 41;
    private static final long LEADER_ID = 9L;

    @Mock
    private BookingSurveyRepository bookingSurveyRepository;
    @Mock
    private SurveyItemRepository surveyItemRepository;
    @Mock
    private SurveyAttachmentService surveyAttachmentService;

    private SurveyCrewServiceImpl service;
    private BookingSurvey submitted;

    @BeforeEach
    void setUp() {
        service = new SurveyCrewServiceImpl(bookingSurveyRepository, surveyItemRepository, surveyAttachmentService, new SurveyMapper());
        submitted = BookingSurvey.builder().id(SURVEY_ID).booking(Booking.builder().id(BOOKING_ID).build())
                .status(SurveyStatus.SUBMITTED).build();
    }

    private void givenSubmitted() {
        when(bookingSurveyRepository.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(BOOKING_ID, SurveyStatus.SUBMITTED))
                .thenReturn(Optional.of(submitted));
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class).hasFieldOrPropertyWithValue("errorCode", expected);
    }

    @Test
    @DisplayName("getItemsForMoving: danh sách đồ của lần đã nộp gần nhất, kèm tình trạng đã ghi")
    void testGetItemsForMoving() {
        givenSubmitted();
        when(surveyItemRepository.findAllBySurveyIdOrderByIdAsc(SURVEY_ID)).thenReturn(List.of(
                SurveyItem.builder().id(1).survey(submitted).itemName("Tủ lạnh").quantity(1).pickupCondition("Trầy nhẹ").build()));

        List<SurveyItemResponse> items = service.getItemsForMoving(BOOKING_ID);

        assertThat(items).extracting(SurveyItemResponse::getItemName).containsExactly("Tủ lạnh");
        assertThat(items.get(0).getPickupCondition()).isEqualTo("Trầy nhẹ");
    }

    @Test
    @DisplayName("recordCondition: PICKUP ghi pickup_condition (trim), DROPOFF ghi dropoff_condition, rỗng → xóa")
    void testRecordCondition() {
        givenSubmitted();
        SurveyItem fridge = SurveyItem.builder().id(1).survey(submitted).itemName("Tủ lạnh").quantity(1).build();
        when(surveyItemRepository.findByIdAndSurveyId(1, SURVEY_ID)).thenReturn(Optional.of(fridge));
        when(surveyItemRepository.saveAndFlush(fridge)).thenReturn(fridge);

        SurveyItemResponse picked = service.recordCondition(BOOKING_ID, 1, AttachmentStage.PICKUP, "  Trầy nhẹ cánh trái  ", LEADER_ID);
        assertThat(picked.getPickupCondition()).isEqualTo("Trầy nhẹ cánh trái");
        assertThat(fridge.getDropoffCondition()).isNull();

        service.recordCondition(BOOKING_ID, 1, AttachmentStage.DROPOFF, "Như lúc bốc", LEADER_ID);
        assertThat(fridge.getDropoffCondition()).isEqualTo("Như lúc bốc");
        assertThat(fridge.getPickupCondition()).isEqualTo("Trầy nhẹ cánh trái");

        service.recordCondition(BOOKING_ID, 1, AttachmentStage.PICKUP, "   ", LEADER_ID);
        assertThat(fridge.getPickupCondition()).isNull();
    }

    @Test
    @DisplayName("recordCondition: stage SURVEY → ERR_INVALID_INPUT, không đọc gì")
    void testRecordCondition_SurveyStage() {
        assertError(() -> service.recordCondition(BOOKING_ID, 1, AttachmentStage.SURVEY, "x", LEADER_ID), ErrorCode.ERR_INVALID_INPUT);
        verifyNoInteractions(bookingSurveyRepository, surveyItemRepository);
    }

    @Test
    @DisplayName("recordCondition: món đồ không thuộc lần đã nộp gần nhất → ERR_SURVEY_ITEM_NOT_FOUND")
    void testRecordCondition_ItemNotInSubmittedSurvey() {
        givenSubmitted();
        when(surveyItemRepository.findByIdAndSurveyId(99, SURVEY_ID)).thenReturn(Optional.empty());

        assertError(() -> service.recordCondition(BOOKING_ID, 99, AttachmentStage.PICKUP, "x", LEADER_ID),
                ErrorCode.ERR_SURVEY_ITEM_NOT_FOUND);
        verify(surveyItemRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Đơn chưa có lần đã nộp → ERR_SURVEY_INVALID_STATUS")
    void testNoSubmittedSurvey() {
        when(bookingSurveyRepository.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(BOOKING_ID, SurveyStatus.SUBMITTED))
                .thenReturn(Optional.empty());

        assertError(() -> service.getItemsForMoving(BOOKING_ID), ErrorCode.ERR_SURVEY_INVALID_STATUS);
        assertError(() -> service.recordCondition(BOOKING_ID, 1, AttachmentStage.DROPOFF, "x", LEADER_ID),
                ErrorCode.ERR_SURVEY_INVALID_STATUS);
    }

    @Test
    @DisplayName("uploadPhoto: chuyển cho phần tệp đính kèm với đúng đơn, giai đoạn, thông tin, người tải")
    void testUploadPhoto_Delegates() {
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[]{1});
        AttachmentUploadInfo info = new AttachmentUploadInfo(null, "Tủ lạnh lúc bốc", 1);
        SurveyAttachmentResponse response = SurveyAttachmentResponse.builder().id(100).build();
        when(surveyAttachmentService.uploadForCrew(BOOKING_ID, file, AttachmentStage.PICKUP, info, LEADER_ID)).thenReturn(response);

        assertThat(service.uploadPhoto(BOOKING_ID, file, AttachmentStage.PICKUP, info, LEADER_ID)).isSameAs(response);
    }

    @Test
    @DisplayName("addExtraItem: thêm vào lần đã nộp gần nhất, có pickup_condition (trim), cờ null → false")
    void testAddExtraItem() {
        givenSubmitted();
        when(surveyItemRepository.saveAndFlush(any(SurveyItem.class))).thenAnswer(inv -> {
            SurveyItem item = inv.getArgument(0);
            item.setId(99);
            return item;
        });

        SurveyItemResponse added = service.addExtraItem(BOOKING_ID,
                SurveyItemRequest.builder().itemName(" Máy giặt ").quantity(1).note("Khách khai thiếu").build(),
                "  Móp góc phải ", LEADER_ID);

        assertThat(added.getId()).isEqualTo(99);
        assertThat(added.getItemName()).isEqualTo("Máy giặt");
        assertThat(added.getPickupCondition()).isEqualTo("Móp góc phải");
        verify(surveyItemRepository).saveAndFlush(org.mockito.ArgumentMatchers.argThat(item ->
                item.getSurvey() == submitted && Boolean.FALSE.equals(item.getIsFragile())
                        && Boolean.FALSE.equals(item.getDisassemblyRequired())));
    }

    @Test
    @DisplayName("addExtraItem: thiếu tình trạng lúc bốc → ERR_INVALID_INPUT, không ghi")
    void testAddExtraItem_NoCondition() {
        assertError(() -> service.addExtraItem(BOOKING_ID,
                SurveyItemRequest.builder().itemName("Máy giặt").quantity(1).build(), "  ", LEADER_ID),
                ErrorCode.ERR_INVALID_INPUT);
        verify(surveyItemRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("addExtraItem: đơn chưa có lần đã nộp → ERR_SURVEY_INVALID_STATUS")
    void testAddExtraItem_NoSubmitted() {
        when(bookingSurveyRepository.findFirstByBookingIdAndStatusOrderByCreatedAtDesc(BOOKING_ID, SurveyStatus.SUBMITTED))
                .thenReturn(Optional.empty());

        assertError(() -> service.addExtraItem(BOOKING_ID,
                SurveyItemRequest.builder().itemName("Máy giặt").quantity(1).build(), "Mới", LEADER_ID),
                ErrorCode.ERR_SURVEY_INVALID_STATUS);
    }
}
