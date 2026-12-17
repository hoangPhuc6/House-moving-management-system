package com.example.house_moving_service.modules.payment.service;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.payment.dto.response.BookingCollection;
import com.example.house_moving_service.modules.payment.enums.PaymentStatus;
import com.example.house_moving_service.modules.payment.enums.PaymentType;
import com.example.house_moving_service.modules.payment.repository.PaymentRepository;
import com.example.house_moving_service.modules.payment.repository.projection.BookingAmountByType;
import com.example.house_moving_service.modules.payment.service.impl.PaymentLookupServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentLookupServiceImplTest {

    @Mock
    private PaymentRepository paymentRepository;

    @InjectMocks
    private PaymentLookupServiceImpl paymentLookupService;

    @Test
    @DisplayName("Gộp tổng theo loại; đơn không có phiếu trả số 0")
    void getCollections_groupsByType() {
        when(paymentRepository.sumByBookingAndType(eq(Set.of(1, 2, 3)), eq(PaymentStatus.SUCCESS))).thenReturn(List.of(
                row(1, PaymentType.DEPOSIT, "1000000"),
                row(1, PaymentType.FINAL, "4000000"),
                row(2, PaymentType.DEPOSIT, "800000"),
                row(2, PaymentType.REFUND, "400000")));

        Map<Integer, BookingCollection> result = paymentLookupService.getCollections(Arrays.asList(1, 2, 3, null, 1));

        assertThat(result).containsOnlyKeys(1, 2, 3);
        BookingCollection first = result.get(1);
        assertThat(first.depositPaid()).isEqualByComparingTo("1000000");
        assertThat(first.finalPaid()).isEqualByComparingTo("4000000");
        assertThat(first.refunded()).isEqualByComparingTo("0");
        assertThat(first.totalPaid()).isEqualByComparingTo("5000000");
        assertThat(first.netCollected()).isEqualByComparingTo("5000000");

        BookingCollection cancelled = result.get(2);
        assertThat(cancelled.totalPaid()).isEqualByComparingTo("800000");
        assertThat(cancelled.netCollected()).isEqualByComparingTo("400000");

        assertThat(result.get(3)).isEqualTo(BookingCollection.empty(3));
    }

    @Test
    @DisplayName("Danh sách rỗng hoặc null không truy vấn DB")
    void getCollections_empty() {
        assertThat(paymentLookupService.getCollections(List.of())).isEmpty();
        assertThat(paymentLookupService.getCollections(null)).isEmpty();
        verifyNoInteractions(paymentRepository);
    }

    @Test
    @DisplayName("Một đơn: trả mục của đơn đó; id null báo lỗi")
    void getCollection_single() {
        when(paymentRepository.sumByBookingAndType(any(), eq(PaymentStatus.SUCCESS)))
                .thenReturn(List.of(row(7, PaymentType.DEPOSIT, "500000")));

        BookingCollection collection = paymentLookupService.getCollection(7);
        assertThat(collection.bookingId()).isEqualTo(7);
        assertThat(collection.depositPaid()).isEqualByComparingTo("500000");

        assertThatThrownBy(() -> paymentLookupService.getCollection(null))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ERR_INVALID_INPUT);
    }

    private static BookingAmountByType row(Integer bookingId, PaymentType type, String total) {
        return new BookingAmountByType() {
            @Override
            public Integer getBookingId() {
                return bookingId;
            }

            @Override
            public PaymentType getPaymentType() {
                return type;
            }

            @Override
            public BigDecimal getTotal() {
                return new BigDecimal(total);
            }
        };
    }
}
