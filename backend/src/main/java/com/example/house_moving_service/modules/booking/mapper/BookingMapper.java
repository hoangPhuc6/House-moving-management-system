package com.example.house_moving_service.modules.booking.mapper;

import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingItemResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingServiceResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingStatusHistoryResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingVoucherResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingItem;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingStatusHistory;
import com.example.house_moving_service.modules.booking.entity.BookingVoucher;
import com.example.house_moving_service.modules.booking.util.RouteAccessNoteCodec;
import com.example.house_moving_service.modules.identity.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.List;

@Component
@RequiredArgsConstructor
public class BookingMapper {

    private final UserMapper userMapper;

    /**
     * Chuyển đổi sang BookingDetailResponse nhận trực tiếp các sub-entities đã lưu
     * nhằm triệt tiêu hoàn toàn nguy cơ LazyInitializationException
     */
    public BookingDetailResponse toDetailResponse(
            Booking booking,
            BookingRoute route,
            List<BookingItem> items,
            List<com.example.house_moving_service.modules.booking.entity.BookingService> services,
            List<BookingVoucher> vouchers,
            List<BookingStatusHistory> statusHistories) {
        if (booking == null) {
            return null;
        }

        String customerName = null;
        Long customerId = null;
        if (booking.getCustomer() != null) {
            customerId = booking.getCustomer().getId();
            customerName = booking.getCustomer().getFullName();
        }

        return BookingDetailResponse.builder()
                .id(booking.getId())
                .bookingCode(booking.getBookingCode())
                .customerId(customerId)
                .customerName(customerName)
                .contactName(booking.getContactName())
                .contactPhone(booking.getContactPhone())
                .serviceMode(booking.getServiceMode())
                .status(booking.getStatus())
                .finalAmount(booking.getFinalAmount())
                .rentalHours(booking.getRentalHours())
                .cancelMode(booking.getCancelMode())
                .cancelReason(booking.getCancelReason())
                .cancelledAt(booking.getCancelledAt())
                .note(booking.getNote())
                .desiredStartAt(booking.getDesiredStartAt())
                .createdAt(booking.getCreatedAt())
                .updatedAt(booking.getUpdatedAt())
                .route(toRouteResponse(route))
                .items(items != null ? items.stream().map(this::toItemResponse).toList() : Collections.emptyList())
                .services(services != null ? services.stream().map(this::toServiceResponse).toList()
                        : Collections.emptyList())
                .vouchers(vouchers != null ? vouchers.stream().map(this::toVoucherResponse).toList()
                        : Collections.emptyList())
                .statusHistories(
                        statusHistories != null ? statusHistories.stream().map(this::toStatusHistoryResponse).toList()
                                : Collections.emptyList())
                .build();
    }

    /**
     * Chuyển đổi Entity Booking sang BookingDetailResponse dựa trên các quan hệ có
     * sẵn của Entity
     */
    public BookingDetailResponse toDetailResponse(Booking booking) {
        if (booking == null) {
            return null;
        }
        return toDetailResponse(
                booking,
                booking.getRoute(),
                booking.getItems(),
                booking.getServices(),
                booking.getVouchers(),
                booking.getStatusHistories());
    }

    /**
     * Chuyển đổi sang tóm tắt danh sách đơn hàng BookingSummaryResponse
     */
    public BookingSummaryResponse toSummaryResponse(Booking booking) {
        if (booking == null) {
            return null;
        }

        String pickupAddress = booking.getRoute() != null ? booking.getRoute().getPickupAddress() : null;
        String dropoffAddress = booking.getRoute() != null ? booking.getRoute().getDropoffAddress() : null;

        return BookingSummaryResponse.builder()
                .id(booking.getId())
                .bookingCode(booking.getBookingCode())
                .serviceMode(booking.getServiceMode())
                .status(booking.getStatus())
                .finalAmount(booking.getFinalAmount())
                .pickupAddress(pickupAddress)
                .dropoffAddress(dropoffAddress)
                .desiredStartAt(booking.getDesiredStartAt())
                .createdAt(booking.getCreatedAt())
                .build();
    }

    public BookingRouteResponse toRouteResponse(BookingRoute route) {
        if (route == null) {
            return null;
        }
        return BookingRouteResponse.builder()
                .id(route.getId())
                .pickupProvince(route.getPickupProvince())
                .pickupWard(route.getPickupWard())
                .pickupStreet(route.getPickupStreet())
                .pickupAddress(route.getPickupAddress())
                .pickupLat(route.getPickupLat())
                .pickupLng(route.getPickupLng())
                .pickupHouseType(route.getPickupHouseType())
                .pickupFloor(route.getPickupFloor())
                .pickupNote(route.getPickupNote())
                .dropoffProvince(route.getDropoffProvince())
                .dropoffWard(route.getDropoffWard())
                .dropoffStreet(route.getDropoffStreet())
                .dropoffAddress(route.getDropoffAddress())
                .dropoffLat(route.getDropoffLat())
                .dropoffLng(route.getDropoffLng())
                .dropoffHouseType(route.getDropoffHouseType())
                .dropoffFloor(route.getDropoffFloor())
                .dropoffNote(route.getDropoffNote())
                .estimatedDistanceKm(route.getEstimatedDistanceKm())
                .depotToPickupKm(route.getDepotToPickupKm())
                .depotToDropoffKm(route.getDepotToDropoffKm())
                .outOfServiceArea(route.isOutOfServiceArea())
                .pickupAccess(RouteAccessNoteCodec.parse(route.getPickupNote()))
                .dropoffAccess(RouteAccessNoteCodec.parse(route.getDropoffNote()))
                .build();
    }

    public BookingItemResponse toItemResponse(BookingItem item) {
        if (item == null) {
            return null;
        }
        return BookingItemResponse.builder()
                .id(item.getId())
                .itemName(item.getItemName())
                .quantity(item.getQuantity())
                .estimatedVolumeM3(item.getEstimatedVolumeM3())
                .isFragile(item.getIsFragile())
                .packingRequired(item.getPackingRequired())
                .disassemblyRequired(item.getDisassemblyRequired())
                .note(item.getNote())
                .build();
    }

    public BookingServiceResponse toServiceResponse(
            com.example.house_moving_service.modules.booking.entity.BookingService bs) {
        if (bs == null) {
            return null;
        }
        Integer serviceId = bs.getService() != null ? bs.getService().getId() : null;
        String serviceName = bs.getService() != null ? bs.getService().getName() : null;
        BigDecimal priceApplied = bs.getPriceApplied();
        Integer quantity = bs.getQuantity() != null ? bs.getQuantity() : 1;
        BigDecimal totalPrice = priceApplied != null
                ? priceApplied.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        return BookingServiceResponse.builder()
                .id(bs.getId())
                .serviceId(serviceId)
                .serviceName(serviceName)
                .priceApplied(priceApplied)
                .quantity(quantity)
                .totalPrice(totalPrice)
                .note(bs.getNote())
                .autoApplied(bs.getService() != null && bs.getService().getCode() != null)
                .build();
    }

    public BookingVoucherResponse toVoucherResponse(BookingVoucher bv) {
        if (bv == null) {
            return null;
        }
        Integer voucherId = bv.getVoucher() != null ? bv.getVoucher().getId() : null;
        String code = bv.getVoucher() != null ? bv.getVoucher().getCode() : null;
        String title = bv.getVoucher() != null ? bv.getVoucher().getTitle() : null;

        return BookingVoucherResponse.builder()
                .id(bv.getId())
                .voucherId(voucherId)
                .voucherCode(code)
                .voucherTitle(title)
                .discountAmount(bv.getDiscountAmount())
                .appliedDate(bv.getAppliedDate())
                .build();
    }

    public BookingStatusHistoryResponse toStatusHistoryResponse(BookingStatusHistory bsh) {
        if (bsh == null) {
            return null;
        }
        Long changedById = bsh.getChangedBy() != null ? bsh.getChangedBy().getId() : null;
        String changedByName = bsh.getChangedBy() != null ? userMapper.getFullName(bsh.getChangedBy()) : null;

        return BookingStatusHistoryResponse.builder()
                .id(bsh.getId())
                .oldStatus(bsh.getOldStatus())
                .newStatus(bsh.getNewStatus())
                .changedById(changedById)
                .changedByName(changedByName)
                .changedAt(bsh.getChangedAt())
                .note(bsh.getNote())
                .build();
    }
}
