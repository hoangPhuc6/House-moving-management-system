package com.example.house_moving_service.modules.scheduling.mapper;

import com.example.house_moving_service.modules.booking.dto.response.BookingRouteResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.quotation.dto.response.RevisionSummary;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerMovingTripResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.FieldMovingScheduleResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.LeaderContact;
import com.example.house_moving_service.modules.scheduling.dto.response.ManagementMovingTripResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingScheduleSummaryResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingStaffResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingVehicleResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleIncidentResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleIncident;
import com.example.house_moving_service.modules.scheduling.helper.MovingLogParser;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Chuyển chuyến, phân công và sự cố xe sang response. Danh sách phân công truyền vào được nạp sẵn kèm nhân viên / xe
 * (JOIN FETCH); các hàm cho khách và danh sách tự bỏ dòng đã hủy.
 */
@Component
public class MovingScheduleMapper {

    public MovingStaffResponse toStaffResponse(ScheduleStaffAssignment assignment) {
        Staff staff = assignment.getStaff();
        Vehicle vehicle = assignment.getVehicle();
        return MovingStaffResponse.builder()
                .assignmentId(assignment.getId())
                .staffId(staff.getId())
                .userId(staff.getUserId())
                .staffCode(staff.getStaffCode())
                .fullName(staff.getFullName())
                .phoneNumber(phoneOf(staff))
                .role(assignment.getRole())
                .vehicleId(vehicle != null ? vehicle.getId() : null)
                .licensePlate(vehicle != null ? vehicle.getLicensePlate() : null)
                .leader(assignment.isLeader())
                .status(assignment.getStatus())
                .build();
    }

    public MovingVehicleResponse toVehicleResponse(ScheduleVehicleAssignment assignment) {
        Vehicle vehicle = assignment.getVehicle();
        return MovingVehicleResponse.builder()
                .assignmentId(assignment.getId())
                .vehicleId(vehicle.getId())
                .licensePlate(vehicle.getLicensePlate())
                .vehicleTypeId(vehicle.getVehicleType() != null ? vehicle.getVehicleType().getId() : null)
                .vehicleTypeName(vehicle.getVehicleType() != null ? vehicle.getVehicleType().getName() : null)
                .capacityTons(vehicle.getVehicleType() != null ? vehicle.getVehicleType().getCapacityTons() : null)
                .status(assignment.getStatus())
                .build();
    }

    /** Chi tiết cho nhân viên được phân công: đội và xe còn hiệu lực, nhật ký, lộ trình, liên hệ khách. */
    public FieldMovingScheduleResponse toFieldResponse(MovingSchedule schedule, BookingSnapshot booking, BookingRouteResponse route,
                                                       ScheduleStaffAssignment mine,
                                                       List<ScheduleStaffAssignment> staff,
                                                       List<ScheduleVehicleAssignment> vehicles,
                                                       List<RevisionSummary> revisions,
                                                       boolean materialsRequired) {
        return fieldBase(schedule, booking, mine)
                .revisions(revisions)
                .materialsRequired(materialsRequired)
                .contactName(booking.contactName())
                .contactPhone(booking.contactPhone())
                .route(route)
                .staff(staff.stream().filter(ScheduleStaffAssignment::isActive).map(this::toStaffResponse).toList())
                .vehicles(vehicles.stream().filter(ScheduleVehicleAssignment::isActive).map(this::toVehicleResponse).toList())
                .logs(MovingLogParser.parse(schedule.getNote()))
                .build();
    }

    /** Một dòng trong "chuyến của tôi": booking của chuyến phải đã được fetch. */
    public FieldMovingScheduleResponse toFieldSummary(ScheduleStaffAssignment mine) {
        MovingSchedule schedule = mine.getMovingSchedule();
        return FieldMovingScheduleResponse.builder()
                .id(schedule.getId())
                .bookingId(schedule.getBooking().getId())
                .bookingCode(schedule.getBooking().getBookingCode())
                .bookingStatus(schedule.getBooking().getStatus())
                .serviceMode(schedule.getBooking().getServiceMode())
                .fieldStage(schedule.currentFieldStage())
                .scheduledStartAt(schedule.getScheduledStartAt())
                .scheduledEndAt(schedule.getScheduledEndAt())
                .actualStartAt(schedule.getActualStartAt())
                .actualEndAt(schedule.getActualEndAt())
                .myRole(mine.getRole())
                .iAmLeader(mine.isLeader())
                .myLicensePlate(mine.getVehicle() != null ? mine.getVehicle().getLicensePlate() : null)
                .build();
    }

    private FieldMovingScheduleResponse.FieldMovingScheduleResponseBuilder fieldBase(MovingSchedule schedule,
                                                                                     BookingSnapshot booking,
                                                                                     ScheduleStaffAssignment mine) {
        return FieldMovingScheduleResponse.builder()
                .id(schedule.getId())
                .bookingId(booking.id())
                .bookingCode(booking.bookingCode())
                .bookingStatus(booking.status())
                .serviceMode(schedule.getBooking().getServiceMode())
                .fieldStage(schedule.currentFieldStage())
                .scheduledStartAt(schedule.getScheduledStartAt())
                .scheduledEndAt(schedule.getScheduledEndAt())
                .actualStartAt(schedule.getActualStartAt())
                .actualEndAt(schedule.getActualEndAt())
                .delayMinutes(MovingLogParser.delayMinutes(schedule))
                .myRole(mine.getRole())
                .iAmLeader(mine.isLeader())
                .myLicensePlate(mine.getVehicle() != null ? mine.getVehicle().getLicensePlate() : null);
    }

    /** Chỉ thông tin khách cần: bước hiện trường, các mốc giờ, biển số xe, họ tên và số điện thoại Leader. */
    public CustomerMovingTripResponse toCustomerTrip(MovingSchedule schedule,
                                                     List<ScheduleStaffAssignment> staff,
                                                     List<ScheduleVehicleAssignment> vehicles,
                                                     boolean materialsRequired) {
        LeaderContact leader = staff.stream()
                .filter(a -> a.isActive() && a.isLeader())
                .findFirst()
                .map(a -> new LeaderContact(a.getStaff().getFullName(), phoneOf(a.getStaff())))
                .orElse(null);
        return CustomerMovingTripResponse.builder()
                .id(schedule.getId())
                .fieldStage(schedule.currentFieldStage())
                .scheduledStartAt(schedule.getScheduledStartAt())
                .scheduledEndAt(schedule.getScheduledEndAt())
                .actualStartAt(schedule.getActualStartAt())
                .actualEndAt(schedule.getActualEndAt())
                .delayMinutes(MovingLogParser.delayMinutes(schedule))
                .waitingMinutes(schedule.getWaitingMinutes())
                .waitFee(schedule.getWaitFee())
                .handoverConfirmedAt(schedule.getHandoverConfirmedAt())
                .licensePlates(vehicles.stream()
                        .filter(ScheduleVehicleAssignment::isActive)
                        .map(a -> a.getVehicle().getLicensePlate())
                        .toList())
                .leader(leader)
                .materialsRequired(materialsRequired)
                .build();
    }

    /** Đầy đủ cho điều phối: nhật ký gốc và đã tách, mọi phân công / xe kể cả đã hủy. */
    public ManagementMovingTripResponse toManagementTrip(MovingSchedule schedule,
                                                         List<ScheduleStaffAssignment> staff,
                                                         List<ScheduleVehicleAssignment> vehicles) {
        return ManagementMovingTripResponse.builder()
                .id(schedule.getId())
                .fieldStage(schedule.currentFieldStage())
                .scheduledStartAt(schedule.getScheduledStartAt())
                .scheduledEndAt(schedule.getScheduledEndAt())
                .actualStartAt(schedule.getActualStartAt())
                .actualEndAt(schedule.getActualEndAt())
                .delayMinutes(MovingLogParser.delayMinutes(schedule))
                .waitingMinutes(schedule.getWaitingMinutes())
                .waitFee(schedule.getWaitFee())
                .handoverConfirmedAt(schedule.getHandoverConfirmedAt())
                .note(schedule.getNote())
                .logs(MovingLogParser.parse(schedule.getNote()))
                .staff(staff.stream().map(this::toStaffResponse).toList())
                .vehicles(vehicles.stream().map(this::toVehicleResponse).toList())
                .createdBy(schedule.getCreatedBy() != null ? schedule.getCreatedBy().getId() : null)
                .createdAt(schedule.getCreatedAt())
                .updatedAt(schedule.getUpdatedAt())
                .build();
    }

    /** Dòng danh sách chuyến cho điều phối; chỉ tính phân công còn hiệu lực. booking của chuyến phải đã được fetch. */
    public MovingScheduleSummaryResponse toSummary(MovingSchedule schedule,
                                                   List<ScheduleStaffAssignment> staff,
                                                   List<ScheduleVehicleAssignment> vehicles) {
        List<ScheduleStaffAssignment> activeStaff = staff.stream().filter(ScheduleStaffAssignment::isActive).toList();
        String leaderName = activeStaff.stream()
                .filter(ScheduleStaffAssignment::isLeader)
                .findFirst()
                .map(a -> a.getStaff().getFullName())
                .orElse(null);
        return MovingScheduleSummaryResponse.builder()
                .id(schedule.getId())
                .bookingId(schedule.getBooking().getId())
                .bookingCode(schedule.getBooking().getBookingCode())
                .bookingStatus(schedule.getBooking().getStatus())
                .fieldStage(schedule.currentFieldStage())
                .scheduledStartAt(schedule.getScheduledStartAt())
                .scheduledEndAt(schedule.getScheduledEndAt())
                .actualStartAt(schedule.getActualStartAt())
                .actualEndAt(schedule.getActualEndAt())
                .leaderName(leaderName)
                .staffCount(activeStaff.size())
                .licensePlates(vehicles.stream()
                        .filter(ScheduleVehicleAssignment::isActive)
                        .map(a -> a.getVehicle().getLicensePlate())
                        .toList())
                .build();
    }

    /** Sự cố xe đầy đủ (điều phối, nhân viên). Xe, xe thay, tài xế thay phải đã được fetch hoặc còn trong transaction. */
    public VehicleIncidentResponse toIncidentResponse(VehicleIncident incident) {
        Vehicle replacement = incident.getReplacementVehicle();
        Staff driver = incident.getReplacementDriver();
        return VehicleIncidentResponse.builder()
                .id(incident.getId())
                .scheduleId(incident.getMovingSchedule().getId())
                .bookingId(incident.getMovingSchedule().getBooking().getId())
                .vehicleId(incident.getVehicle().getId())
                .licensePlate(incident.getVehicle().getLicensePlate())
                .kind(incident.getKind())
                .description(incident.getDescription())
                .status(incident.getStatus())
                .reportedBy(incident.getReportedBy())
                .reportedAt(incident.getReportedAt())
                .replacementVehicleId(replacement != null ? replacement.getId() : null)
                .replacementLicensePlate(replacement != null ? replacement.getLicensePlate() : null)
                .replacementDriverUserId(driver != null ? driver.getUserId() : null)
                .replacementDriverName(driver != null ? driver.getFullName() : null)
                .repairUntil(incident.getRepairUntil())
                .resolvedBy(incident.getResolvedBy())
                .resolvedAt(incident.getResolvedAt())
                .build();
    }

    /** Bản cho khách: loại, trạng thái, các mốc giờ và biển số (xe hỏng, xe thay); không có mô tả nội bộ. */
    public VehicleIncidentResponse toCustomerIncident(VehicleIncident incident) {
        Vehicle replacement = incident.getReplacementVehicle();
        return VehicleIncidentResponse.builder()
                .id(incident.getId())
                .licensePlate(incident.getVehicle().getLicensePlate())
                .kind(incident.getKind())
                .status(incident.getStatus())
                .reportedAt(incident.getReportedAt())
                .replacementLicensePlate(replacement != null ? replacement.getLicensePlate() : null)
                .resolvedAt(incident.getResolvedAt())
                .build();
    }

    // Số điện thoại của hồ sơ nhân viên, chưa có thì lấy của tài khoản
    private static String phoneOf(Staff staff) {
        if (staff.getPhoneNumber() != null && !staff.getPhoneNumber().isBlank()) {
            return staff.getPhoneNumber();
        }
        return staff.getUser() != null ? staff.getUser().getPhoneNumber() : null;
    }
}
