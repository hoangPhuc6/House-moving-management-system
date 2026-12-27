package com.example.house_moving_service.modules.survey.mapper;

import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.survey.dto.response.CustomerSurveyResponse;
import com.example.house_moving_service.modules.survey.dto.response.FieldBookingInfo;
import com.example.house_moving_service.modules.survey.dto.response.FieldSurveyResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyDetailResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyItemResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyStaffResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveySummaryResponse;
import com.example.house_moving_service.modules.survey.dto.response.SurveyTimeSlotResponse;
import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.entity.SurveyItem;
import com.example.house_moving_service.modules.survey.entity.SurveyTimeSlot;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
public class SurveyMapper {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    public SurveyTimeSlotResponse toTimeSlotResponse(SurveyTimeSlot slot) {
        if (slot == null) {
            return null;
        }
        return SurveyTimeSlotResponse.builder()
                .id(slot.getId())
                .startTime(slot.getStartTime())
                .endTime(slot.getEndTime())
                .isActive(slot.getIsActive())
                .label(slot.getLabel())
                .build();
    }

    // Chuỗi hiển thị cho khách, ví dụ "Sáng (08:30 - 11:30)"
    private static String displayLabel(SurveyTimeSlot slot) {
        return slot.getLabel() + " (" + slot.getStartTime().format(TIME_FORMAT) + " - " + slot.getEndTime().format(TIME_FORMAT) + ")";
    }

    public SurveyStaffResponse toStaffResponse(BookingSurvey survey) {
        if (!survey.hasSurveyor()) {
            return null;
        }
        return SurveyStaffResponse.builder()
                .userId(survey.getSurveyorUserId())
                .staffCode(survey.getSurveyorCode())
                .fullName(survey.getSurveyorName())
                .build();
    }

    // Đọc booking / route / staff qua quan hệ entity: danh sách đã fetch join sẵn ở BookingSurveySpecification
    public SurveySummaryResponse toSummary(BookingSurvey survey) {
        Booking booking = survey.getBooking();
        return SurveySummaryResponse.builder()
                .id(survey.getId())
                .bookingId(booking.getId())
                .bookingCode(booking.getBookingCode())
                .contactName(booking.getContactName())
                .contactPhone(booking.getContactPhone())
                .pickupAddress(booking.getRoute() != null ? booking.getRoute().getPickupAddress() : null)
                .surveyMethod(survey.getSurveyMethod())
                .surveyDate(survey.getSurveyDate())
                .timeSlot(toTimeSlotResponse(survey.getTimeSlot()))
                .staff(toStaffResponse(survey))
                .assignedAt(survey.getAssignedAt())
                .desiredStartAt(survey.getBooking().getDesiredStartAt())
                .bookingCreatedAt(survey.getBooking().getCreatedAt())
                .status(survey.getStatus())
                .createdAt(survey.getCreatedAt())
                .build();
    }

    // Chỉ thông tin khách cần biết: không note nội bộ, không tệp đính kèm, không liên hệ riêng của nhân viên
    public CustomerSurveyResponse toCustomerResponse(BookingSurvey survey) {
        return CustomerSurveyResponse.builder()
                .id(survey.getId())
                .surveyMethod(survey.getSurveyMethod())
                .status(survey.getStatus())
                .surveyDate(survey.getSurveyDate())
                .timeSlotLabel(survey.getTimeSlot() != null ? displayLabel(survey.getTimeSlot()) : null)
                .staffName(survey.getSurveyorName())
                .createdAt(survey.getCreatedAt())
                .build();
    }

    public FieldSurveyResponse toFieldResponse(BookingSurvey survey,
                                               BookingSnapshot booking,
                                               BookingRouteResponse route,
                                               List<SurveyItem> items) {
        return FieldSurveyResponse.builder()
                .id(survey.getId())
                .status(survey.getStatus())
                .surveyMethod(survey.getSurveyMethod())
                .surveyDate(survey.getSurveyDate())
                .timeSlot(toTimeSlotResponse(survey.getTimeSlot()))
                .assignedAt(survey.getAssignedAt())
                .assignNote(survey.getAssignNote())
                .booking(FieldBookingInfo.builder()
                        .bookingId(booking.id())
                        .bookingCode(booking.bookingCode())
                        .contactName(booking.contactName())
                        .contactPhone(booking.contactPhone())
                        .desiredStartAt(booking.desiredStartAt())
                        .note(booking.note())
                        .requestedServices(requestedServices(survey.getBooking()))
                        .build())
                .route(route)
                .items(toItemResponses(items))
                .build();
    }

    private static List<String> requestedServices(Booking booking) {
        return booking.getServices() == null ? List.of()
                : booking.getServices().stream().map(s -> s.getService().getName()).toList();
    }

    public SurveyDetailResponse toDetail(BookingSurvey survey,
                                         BookingRouteResponse route,
                                         List<SurveyItem> items,
                                         List<SurveySummaryResponse> previousSurveys) {
        SurveySummaryResponse summary = toSummary(survey);
        return SurveyDetailResponse.builder()
                .id(summary.getId())
                .bookingId(summary.getBookingId())
                .bookingCode(summary.getBookingCode())
                .contactName(summary.getContactName())
                .contactPhone(summary.getContactPhone())
                .pickupAddress(summary.getPickupAddress())
                .surveyMethod(summary.getSurveyMethod())
                .surveyDate(summary.getSurveyDate())
                .timeSlot(summary.getTimeSlot())
                .staff(summary.getStaff())
                .status(summary.getStatus())
                .createdAt(summary.getCreatedAt())
                .assignedBy(survey.getAssignedBy())
                .assignedAt(survey.getAssignedAt())
                .assignNote(survey.getAssignNote())
                .route(route)
                .items(toItemResponses(items))
                .previousSurveys(previousSurveys)
                .build();
    }

    public SurveyItemResponse toItemResponse(SurveyItem item) {
        return SurveyItemResponse.builder()
                .id(item.getId())
                .itemName(item.getItemName())
                .quantity(item.getQuantity())
                .isFragile(item.getIsFragile())
                .disassemblyRequired(item.getDisassemblyRequired())
                .note(item.getNote())
                .pickupCondition(item.getPickupCondition())
                .dropoffCondition(item.getDropoffCondition())
                .build();
    }

    private List<SurveyItemResponse> toItemResponses(List<SurveyItem> items) {
        return items == null ? List.of() : items.stream().map(this::toItemResponse).toList();
    }
}
