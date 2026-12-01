package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.event.TruckOnlyBookingApprovedEvent;
import com.example.house_moving_service.modules.pricing.dto.RouteDistances;
import com.example.house_moving_service.modules.pricing.dto.TruckOnlyOrder;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.entity.QuotationItem;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import com.example.house_moving_service.modules.quotation.service.QuoteService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuotationLookupServiceImplTest {

    @Mock private QuotationRepository quotationRepository;
    @Mock private QuoteService quoteService;

    @Test
    @DisplayName("findEffective: bản ACCEPTED mới nhất, dòng có vị trí lineIndex theo thứ tự")
    void findEffective_ReturnsLatestAccepted() {
        Quotation accepted = Quotation.builder().id(5).booking(Booking.builder().id(1).build()).version(2)
                .status(QuotationStatus.ACCEPTED).finalAmount(new BigDecimal("3000000"))
                .depositRequired(new BigDecimal("900000")).estimatedHours(new BigDecimal("6")).workers(4).build();
        accepted.addItem(QuotationItem.builder().id(11).category(QuoteItemCategory.VEHICLE).itemName("Xe").build());
        accepted.addItem(QuotationItem.builder().id(12).category(QuoteItemCategory.MATERIAL).itemName("Thùng")
                .serviceId(7).quantity(new BigDecimal("20")).build());
        when(quotationRepository.findTopByBookingIdAndStatusOrderByVersionDesc(1, QuotationStatus.ACCEPTED))
                .thenReturn(Optional.of(accepted));

        EffectiveQuotation effective = new QuotationLookupServiceImpl(quotationRepository, new QuotationMapper())
                .findEffective(1).orElseThrow();

        assertThat(effective.version()).isEqualTo(2);
        assertThat(effective.depositRequired()).isEqualByComparingTo("900000");
        assertThat(effective.estimatedHours()).isEqualByComparingTo("6");
        assertThat(effective.lines()).extracting(EffectiveQuotation.Line::lineIndex).containsExactly(0, 1);
        assertThat(effective.lines().get(1).category()).isEqualTo(QuoteItemCategory.MATERIAL);
    }

    @Test
    @DisplayName("findEffective: chưa có bản ACCEPTED → empty")
    void findEffective_None() {
        when(quotationRepository.findTopByBookingIdAndStatusOrderByVersionDesc(1, QuotationStatus.ACCEPTED))
                .thenReturn(Optional.empty());

        assertThat(new QuotationLookupServiceImpl(quotationRepository, new QuotationMapper()).findEffective(1)).isEmpty();
    }

    @Test
    @DisplayName("Listener duyệt đơn thuê xe gọi lập báo giá hệ thống với dữ liệu trong event")
    void truckOnlyApprovedListener_CreatesSystemQuote() {
        TruckOnlyOrder order = TruckOnlyOrder.builder().rentalHours(new BigDecimal("4")).build();
        RouteDistances route = RouteDistances.builder().distanceKm(new BigDecimal("9")).build();

        new TruckOnlyApprovedQuotationListener(quoteService)
                .onTruckOnlyApproved(new TruckOnlyBookingApprovedEvent(3, 8L, order, route));

        verify(quoteService).createSystemQuoteForTruckOnly(3, order, route);
    }
}
