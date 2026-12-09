package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.service.QuoteRevisionService;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateRevisionRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RecordItemConditionRequest;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.survey.dto.request.SurveyItemRequest;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import com.example.house_moving_service.modules.survey.service.SurveyCrewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FieldRevisionServiceImplTest {

    private static final int SCHEDULE_ID = 3;
    private static final int BOOKING_ID = 10;
    private static final long LEADER_ID = 9L;

    @Mock
    private MovingScheduleRepository movingScheduleRepository;
    @Mock
    private SurveyCrewService surveyCrewService;
    @Mock
    private QuoteRevisionService quoteRevisionService;

    private FieldRevisionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FieldRevisionServiceImpl(new FieldLeaderGuard(movingScheduleRepository), surveyCrewService, quoteRevisionService);
    }

    private void givenLeader() {
        when(movingScheduleRepository.findBookingIdById(SCHEDULE_ID)).thenReturn(Optional.of(BOOKING_ID));
        when(movingScheduleRepository.isLeaderOfBooking(BOOKING_ID, LEADER_ID)).thenReturn(true);
    }

    private void givenStage(String stage) {
        when(movingScheduleRepository.lockFieldStageById(SCHEDULE_ID)).thenReturn(Optional.of(stage));
    }

    private static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class).hasFieldOrPropertyWithValue("errorCode", expected);
    }

    private static CreateRevisionRequest.NewItem washer() {
        return CreateRevisionRequest.NewItem.builder().itemName("Máy giặt").quantity(1).isFragile(true)
                .pickupCondition("Móp góc phải").build();
    }

    private static CreateRevisionRequest request() {
        return CreateRevisionRequest.builder()
                .note("Khách khai thiếu máy giặt")
                .newItems(List.of(washer()))
                .workers(4)
                .quantityChanges(List.of(new CreateRevisionRequest.QuantityChangeLine(2, new BigDecimal("12"))))
                .offCatalog(List.of(CreateRevisionRequest.OffCatalogLine.builder()
                        .name("Bốc máy giặt").category(QuoteItemCategory.SURCHARGE).unit("cái")
                        .quantity(BigDecimal.ONE).unitPrice(new BigDecimal("150000")).note("Đồ khai thiếu").build()))
                .build();
    }

    @Test
    @DisplayName("Chuyến không tồn tại → 8001; không phải Leader → 8004, không đụng khảo sát / báo giá")
    void testAccess() {
        when(movingScheduleRepository.findBookingIdById(SCHEDULE_ID)).thenReturn(Optional.empty());
        assertError(() -> service.getItems(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND);

        when(movingScheduleRepository.findBookingIdById(SCHEDULE_ID)).thenReturn(Optional.of(BOOKING_ID));
        when(movingScheduleRepository.isLeaderOfBooking(BOOKING_ID, LEADER_ID)).thenReturn(false);
        assertError(() -> service.getItems(SCHEDULE_ID, LEADER_ID), ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        assertError(() -> service.createRevision(SCHEDULE_ID, request(), LEADER_ID), ErrorCode.ERR_MOVING_NOT_SUPERVISOR);
        verifyNoInteractions(surveyCrewService, quoteRevisionService);
    }

    @Test
    @DisplayName("Leader xem đồ và ghi tình trạng theo đơn của chuyến")
    void testItemsAndCondition() {
        givenLeader();

        service.getItems(SCHEDULE_ID, LEADER_ID);
        service.recordCondition(SCHEDULE_ID, 5,
                RecordItemConditionRequest.builder().stage(AttachmentStage.PICKUP).condition("Trầy").build(), LEADER_ID);

        verify(surveyCrewService).getItemsForMoving(BOOKING_ID);
        verify(surveyCrewService).recordCondition(BOOKING_ID, 5, AttachmentStage.PICKUP, "Trầy", LEADER_ID);
    }

    @Test
    @DisplayName("Lập bản phát sinh: đổi request thành QuoteChanges, note kèm đồ phát sinh; lập bản trước rồi thêm đồ")
    void testCreateRevision() {
        givenLeader();
        givenStage("MATERIALS_PICKED");
        QuotationResponse v2 = QuotationResponse.builder().id(101).version(2).build();
        when(quoteRevisionService.revise(eq(BOOKING_ID), any(), eq(LEADER_ID), anyString())).thenReturn(v2);

        QuotationResponse response = service.createRevision(SCHEDULE_ID, request(), LEADER_ID);

        assertThat(response.getVersion()).isEqualTo(2);
        ArgumentCaptor<QuoteChanges> changes = ArgumentCaptor.forClass(QuoteChanges.class);
        InOrder order = inOrder(quoteRevisionService, surveyCrewService);
        order.verify(quoteRevisionService).revise(eq(BOOKING_ID), changes.capture(), eq(LEADER_ID),
                eq("Khách khai thiếu máy giặt. Đồ phát sinh: Máy giặt x1"));
        ArgumentCaptor<SurveyItemRequest> item = ArgumentCaptor.forClass(SurveyItemRequest.class);
        order.verify(surveyCrewService).addExtraItem(eq(BOOKING_ID), item.capture(), eq("Móp góc phải"), eq(LEADER_ID));

        assertThat(changes.getValue().workers()).isEqualTo(4);
        assertThat(changes.getValue().quantityChanges())
                .containsExactly(new QuoteChanges.QuantityChange(2, new BigDecimal("12")));
        assertThat(changes.getValue().offCatalog()).singleElement()
                .satisfies(o -> assertThat(o.category()).isEqualTo(QuoteItemCategory.SURCHARGE));
        assertThat(item.getValue().getItemName()).isEqualTo("Máy giặt");
        assertThat(item.getValue().getIsFragile()).isTrue();
    }

    @Test
    @DisplayName("Đội đã bắt đầu làm (WORKING) → 8002, không lập bản phát sinh")
    void testCreateRevision_AfterWorkStarted() {
        givenLeader();
        givenStage("WORKING");

        assertError(() -> service.createRevision(SCHEDULE_ID, request(), LEADER_ID), ErrorCode.ERR_MOVING_INVALID_STATUS);
        verifyNoInteractions(quoteRevisionService, surveyCrewService);
    }

    @Test
    @DisplayName("Chỉ thêm đồ, không đổi giá → ERR_INVALID_INPUT, không lập bản, không thêm đồ")
    void testCreateRevision_NoPriceChange() {
        givenLeader();
        givenStage("NOT_STARTED");
        CreateRevisionRequest onlyItems = CreateRevisionRequest.builder().note("Thêm đồ").newItems(List.of(washer())).build();

        assertError(() -> service.createRevision(SCHEDULE_ID, onlyItems, LEADER_ID), ErrorCode.ERR_INVALID_INPUT);
        verify(quoteRevisionService, never()).revise(any(), any(), any(), any());
        verifyNoInteractions(surveyCrewService);
    }
}
