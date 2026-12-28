package com.example.house_moving_service.modules.booking.mapper;

import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingServiceResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingAuditLogResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingVehicleResponse;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingRoute;
import com.example.house_moving_service.modules.booking.entity.BookingVehicle;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.util.BookingAuditAction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class BookingMapper {

    /**
     * Chuyển đổi sang BookingDetailResponse nhận trực tiếp các sub-entities đã lưu
     * nhằm triệt tiêu hoàn toàn nguy cơ LazyInitializationException
     */
    public BookingDetailResponse toDetailResponse(
            Booking booking,
            BookingRoute route,
            List<com.example.house_moving_service.modules.booking.entity.BookingService> services,
            List<BookingAuditLog> auditLogs) {
        if (booking == null) {
            return null;
        }

        // Chỉ lấy id từ quan hệ (không nạp entity khách); tên chủ tài khoản do service điền qua BookingPeopleLookup
        Long customerId = booking.getCustomer() != null ? booking.getCustomer().getId() : null;

        return BookingDetailResponse.builder()
                .id(booking.getId())
                .bookingCode(booking.getBookingCode())
                .customerId(customerId)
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
                .services(services != null ? services.stream().map(this::toServiceResponse).toList()
                        : Collections.emptyList())
                .auditLogs(
                        auditLogs != null ? auditLogs.stream().map(this::toAuditLogResponse).toList()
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
                booking.getServices(),
                booking.getAuditLogs());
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
                .rentalHours(booking.getRentalHours())
                .contactName(booking.getContactName())
                .contactPhone(booking.getContactPhone())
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
                .build();
    }

    public BookingServiceResponse toServiceResponse(
            com.example.house_moving_service.modules.booking.entity.BookingService bs) {
        if (bs == null) {
            return null;
        }
        return BookingServiceResponse.builder()
                .id(bs.getId())
                .serviceId(bs.getService() != null ? bs.getService().getId() : null)
                .serviceName(bs.getService() != null ? bs.getService().getName() : null)
                .unit(bs.getService() != null ? bs.getService().getUnit() : null)
                .quantity(bs.getQuantity() != null ? bs.getQuantity() : 1)
                .note(bs.getNote())
                .build();
    }

    public BookingVehicleResponse toVehicleResponse(BookingVehicle vehicle) {
        if (vehicle == null) {
            return null;
        }
        return BookingVehicleResponse.builder()
                .id(vehicle.getId())
                .vehicleTypeId(vehicle.getVehicleType() != null ? vehicle.getVehicleType().getId() : null)
                .vehicleTypeName(vehicle.getVehicleType() != null ? vehicle.getVehicleType().getName() : null)
                .quantity(vehicle.getQuantity())
                .build();
    }

    public List<BookingVehicleResponse> toVehicleResponses(List<BookingVehicle> vehicles) {
        return vehicles == null ? Collections.emptyList() : vehicles.stream().map(this::toVehicleResponse).toList();
    }

    /**
     * Dòng thời gian cho khách: các dòng đổi trạng thái, dòng giá chốt và các việc khách cần biết dù đơn chưa đổi
     * trạng thái ({@link #CUSTOMER_NOTICE_ACTIONS}); không lộ người thao tác (chỉ vai trò);
     * ghi chú chỉ giữ ở các dòng viết cho khách đọc (lý do hủy / từ chối / hết hạn, giá chốt). Không nạp tài khoản
     * người thao tác.
     */
    public List<BookingAuditLogResponse> toCustomerTimeline(List<BookingAuditLog> entries) {
        if (entries == null) {
            return Collections.emptyList();
        }
        return entries.stream()
                .filter(BookingMapper::isCustomerVisible)
                .map(entry -> BookingAuditLogResponse.builder()
                        .id(entry.getId())
                        .actorRole(entry.getActorRole())
                        .action(entry.getAction())
                        .detail(CUSTOMER_DETAIL_ACTIONS.contains(entry.getAction()) ? entry.getDetail() : null)
                        .oldStatus(entry.getOldStatus())
                        .newStatus(entry.getNewStatus())
                        .createdAt(entry.getCreatedAt())
                        .build())
                .toList();
    }

    // Dòng có ghi chú viết cho khách đọc
    private static final Set<String> CUSTOMER_DETAIL_ACTIONS = Set.of(
            BookingAuditAction.CANCELLED,
            BookingAuditAction.REVIEW_REJECTED,
            BookingAuditAction.QUOTE_EXPIRED,
            BookingAuditAction.FINAL_AMOUNT_SET,
            "RESCHEDULE_REQUESTED", "RESCHEDULE_REJECTED");

    // Việc khách cần được báo dù đơn chưa đổi trạng thái. Ghi chú của các dòng này là nội bộ nên vẫn ẩn (null), giao
    // diện hiện câu theo mã. Mã của module khác viết chuỗi: booking không phụ thuộc các module đó.
    private static final Set<String> CUSTOMER_NOTICE_ACTIONS = Set.of(
            BookingAuditAction.FINAL_AMOUNT_SET,
            "SURVEYOR_ASSIGNED", "SURVEYOR_UNASSIGNED", "SURVEY_RESCHEDULED", "SURVEY_CANCELLED", "SURVEY_FAILED", "SURVEY_RESURVEY",
            "QUOTE_SENT", "QUOTE_REVISED",
            "SCHEDULE_RESCHEDULED", "RESCHEDULE_REQUESTED", "RESCHEDULE_REJECTED", "WAIT_STARTED", "SETTLEMENT_SENT", "DEPOSIT_HELD",
            "DEPOSIT_REFUND_CREATED", "REFUND_CREATED", "REFUND_PAID");

    private static boolean isCustomerVisible(BookingAuditLog entry) {
        return entry.getNewStatus() != null || CUSTOMER_NOTICE_ACTIONS.contains(entry.getAction());
    }

    /** Toàn bộ nhật ký cho phía quản lý, kèm tên người thao tác đã tra sẵn (users.id → họ tên). */
    public List<BookingAuditLogResponse> toAuditLogResponses(List<BookingAuditLog> entries, Map<Long, String> actorNames) {
        if (entries == null) {
            return Collections.emptyList();
        }
        return entries.stream().map(entry -> {
            BookingAuditLogResponse response = toAuditLogResponse(entry);
            if (response.getActorUserId() != null && actorNames != null) {
                response.setActorName(actorNames.get(response.getActorUserId()));
            }
            return response;
        }).toList();
    }

    /** Một dòng nhật ký, không có tên người thao tác (không nạp entity tài khoản). */
    public BookingAuditLogResponse toAuditLogResponse(BookingAuditLog entry) {
        if (entry == null) {
            return null;
        }
        return BookingAuditLogResponse.builder()
                .id(entry.getId())
                .actorUserId(entry.getActorUser() != null ? entry.getActorUser().getId() : null)
                .actorRole(entry.getActorRole())
                .action(entry.getAction())
                .detail(entry.getDetail())
                .oldStatus(entry.getOldStatus())
                .newStatus(entry.getNewStatus())
                .createdAt(entry.getCreatedAt())
                .build();
    }
}
