package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import com.example.house_moving_service.modules.scheduling.dto.request.ReportVehicleIncidentRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ResolveVehicleIncidentRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.VehicleIncidentFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleIncidentResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ResourceDowntime;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleIncident;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeReason;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeTarget;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.IncidentStatus;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import com.example.house_moving_service.modules.scheduling.mapper.MovingScheduleMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ResourceDowntimeRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleIncidentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleRepository;
import com.example.house_moving_service.modules.scheduling.repository.specification.VehicleIncidentSpecification;
import com.example.house_moving_service.modules.scheduling.service.VehicleIncidentService;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleIncidentServiceImpl implements VehicleIncidentService {

    static final String TAG_INCIDENT = "VEHICLE_INCIDENT";
    static final String TAG_INCIDENT_RESOLVED = "VEHICLE_INCIDENT_RESOLVED";
    static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("reportedAt"), Sort.Order.desc("id"));

    // Đơn có đội đang được giữ: báo sự cố được khi đã xếp đội hoặc đang chạy
    static final Set<BookingStatus> REPORTABLE_BOOKING_STATUSES = EnumSet.of(BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT);
    // Thay xe / tài xế được khi đơn còn giữ đội (giống TripActivity)
    static final Set<BookingStatus> REPLACEABLE_BOOKING_STATUSES = EnumSet.of(
            BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED, BookingStatus.IN_TRANSIT);

    private final VehicleIncidentRepository incidentRepository;
    private final MovingScheduleRepository movingScheduleRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final VehicleRepository vehicleRepository;
    private final ResourceDowntimeRepository downtimeRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final StaffLookupService staffLookupService;
    private final ResourceLocks resourceLocks;
    private final ResourceConflictChecker conflictChecker;
    private final MovingScheduleMapper movingScheduleMapper;
    private final Clock clock;

    // ===================================================================== nhân viên

    @Override
    @Transactional(rollbackFor = Exception.class)
    public VehicleIncidentResponse report(Integer scheduleId, ReportVehicleIncidentRequest request, Long userId) {
        MovingSchedule schedule = movingScheduleRepository.findByIdForUpdate(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        requireAssigned(scheduleId, userId);
        Integer bookingId = schedule.getBooking().getId();
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        if (!REPORTABLE_BOOKING_STATUSES.contains(booking.status())
                || schedule.currentFieldStage() == FieldStage.HANDED_OVER) {
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }

        Vehicle vehicle = activeVehicleRow(scheduleId, request.getVehicleId())
                .map(ScheduleVehicleAssignment::getVehicle)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID,
                        "xe #" + request.getVehicleId() + " không chạy chuyến này"));
        if (incidentRepository.existsByMovingScheduleIdAndVehicleIdAndStatus(scheduleId, vehicle.getId(), IncidentStatus.REPORTED)) {
            throw new AppException(ErrorCode.ERR_INCIDENT_INVALID_STATUS,
                    "xe " + vehicle.getLicensePlate() + " đã có sự cố chưa xử lý trên chuyến này");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        VehicleIncident incident = incidentRepository.save(VehicleIncident.builder()
                .movingSchedule(schedule)
                .vehicle(vehicle)
                .kind(request.getKind())
                .description(request.getDescription().trim())
                .status(IncidentStatus.REPORTED)
                .reportedBy(userId)
                .reportedAt(now)
                .build());

        String detail = "Sự cố #" + incident.getId() + " xe " + vehicle.getLicensePlate() + " (" + request.getKind() + "): "
                + request.getDescription().trim();
        schedule.appendNote(TAG_INCIDENT, userId, detail, now);
        movingScheduleRepository.save(schedule);
        bookingAuditLogger.log(bookingId, userId, MovingAuditAction.VEHICLE_INCIDENT_REPORTED,
                "Chuyến #" + scheduleId + ": " + detail);
        log.info("Vehicle incident id: {} reported on schedule id: {} vehicle id: {} by user id: {}",
                incident.getId(), scheduleId, vehicle.getId(), userId);
        return movingScheduleMapper.toIncidentResponse(incident);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VehicleIncidentResponse> getOfSchedule(Integer scheduleId, Long userId) {
        if (!movingScheduleRepository.existsById(scheduleId)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId);
        }
        requireAssigned(scheduleId, userId);
        return incidentRepository.findAllOfSchedule(scheduleId).stream()
                .map(movingScheduleMapper::toIncidentResponse)
                .toList();
    }

    // ===================================================================== điều phối

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VehicleIncidentResponse> search(VehicleIncidentFilterRequest filter, Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), DEFAULT_SORT);
        return PageResponse.from(incidentRepository.findAll(VehicleIncidentSpecification.filter(filter), sorted)
                .map(movingScheduleMapper::toIncidentResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public VehicleIncidentResponse getById(Integer id) {
        return movingScheduleMapper.toIncidentResponse(incidentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_INCIDENT_NOT_FOUND, id)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public VehicleIncidentResponse resolve(Integer id, ResolveVehicleIncidentRequest request, Long actorUserId) {
        // Thứ tự khóa giống phân công: chuyến → đơn → xe → người; dòng sự cố khóa sau chuyến
        // Chỉ đọc id chuyến (không nạp entity) để bản đọc sau khi khóa là mới nhất
        Integer scheduleId = incidentRepository.findScheduleIdById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_INCIDENT_NOT_FOUND, id));
        MovingSchedule schedule = movingScheduleRepository.findByIdForUpdate(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(schedule.getBooking().getId());
        VehicleIncident incident = incidentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_INCIDENT_NOT_FOUND, id));
        if (incident.getStatus() != IncidentStatus.REPORTED) {
            throw new AppException(ErrorCode.ERR_INCIDENT_INVALID_STATUS, "sự cố đã " + incident.getStatus());
        }

        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        if (request.getRepairUntil() != null && request.getRepairUntil().isBefore(today)) {
            throw new AppException(ErrorCode.ERR_DOWNTIME_INVALID, "repairUntil phải từ hôm nay trở đi");
        }
        boolean replacing = request.getReplacementVehicleId() != null || request.getReplacementDriverUserId() != null;
        if (replacing && (!REPLACEABLE_BOOKING_STATUSES.contains(booking.status())
                || schedule.currentFieldStage() == FieldStage.HANDED_OVER)) {
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }

        // Phần còn lại của chuyến: từ bây giờ (hoặc giờ hẹn nếu chưa tới) đến giờ hẹn kết thúc; chuyến đã trễ quá giờ
        // kết thúc thì giữ xe / người thay thêm 1 giờ
        LocalDateTime windowStart = now.isAfter(schedule.getScheduledStartAt()) ? now : schedule.getScheduledStartAt();
        LocalDateTime windowEnd = schedule.getScheduledEndAt().isAfter(windowStart)
                ? schedule.getScheduledEndAt() : windowStart.plusHours(1);

        Vehicle broken = incident.getVehicle();
        List<String> actions = new ArrayList<>();
        Vehicle driven = broken;
        if (request.getReplacementVehicleId() != null) {
            driven = replaceVehicle(schedule, broken, request.getReplacementVehicleId(), windowStart, windowEnd);
            incident.setReplacementVehicle(driven);
            actions.add("thay xe " + broken.getLicensePlate() + " → " + driven.getLicensePlate());
        }
        if (request.getReplacementDriverUserId() != null) {
            Staff driver = replaceDriver(schedule, driven, request.getReplacementDriverUserId(), windowStart, windowEnd);
            incident.setReplacementDriver(driver);
            actions.add("tài xế thay " + driver.getFullName());
        }
        if (request.getRepairUntil() != null) {
            downtimeRepository.save(ResourceDowntime.builder()
                    .target(DowntimeTarget.VEHICLE)
                    .vehicle(broken)
                    .reason(DowntimeReason.REPAIR)
                    .fromDate(today)
                    .toDate(request.getRepairUntil())
                    .note("Sửa sau sự cố #" + incident.getId())
                    .createdBy(actorUserId)
                    .build());
            actions.add("xe " + broken.getLicensePlate() + " nghỉ sửa tới " + request.getRepairUntil());
        }
        if (actions.isEmpty()) {
            actions.add("xử lý tại chỗ");
        }

        incident.setRepairUntil(request.getRepairUntil());
        incident.setStatus(IncidentStatus.RESOLVED);
        incident.setResolvedBy(actorUserId);
        incident.setResolvedAt(now);
        incidentRepository.save(incident);

        String note = request.getNote() != null && !request.getNote().isBlank() ? ". Ghi chú: " + request.getNote().trim() : "";
        String detail = "Sự cố #" + incident.getId() + ": " + String.join("; ", actions) + note;
        schedule.appendNote(TAG_INCIDENT_RESOLVED, actorUserId, detail, now);
        movingScheduleRepository.save(schedule);
        bookingAuditLogger.log(booking.id(), actorUserId, MovingAuditAction.VEHICLE_INCIDENT_RESOLVED,
                "Chuyến #" + scheduleId + ": " + detail);
        log.info("Vehicle incident id: {} resolved by user id: {} ({})", id, actorUserId, detail);
        return movingScheduleMapper.toIncidentResponse(incident);
    }

    /**
     * Gỡ xe hỏng khỏi chuyến, thêm xe thay (ACTIVE, chưa chạy chuyến này, rảnh trong phần còn lại của chuyến) và chuyển
     * người đang gắn với xe hỏng sang xe thay. Trả xe thay.
     */
    private Vehicle replaceVehicle(MovingSchedule schedule, Vehicle broken, Integer replacementId,
                                   LocalDateTime start, LocalDateTime end) {
        Integer scheduleId = schedule.getId();
        Vehicle replacement = vehicleRepository.findWithTypeById(replacementId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VEHICLE_NOT_FOUND, replacementId));
        if (replacement.getStatus() != VehicleStatus.ACTIVE) {
            throw new AppException(ErrorCode.ERR_MOVING_VEHICLE_UNAVAILABLE, replacement.getLicensePlate() + " đã ngừng dùng");
        }
        List<ScheduleVehicleAssignment> rows = vehicleAssignmentRepository.findAllByMovingScheduleId(scheduleId);
        if (rows.stream().anyMatch(a -> a.isActive() && a.getVehicle().getId().equals(replacementId))) {
            throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID,
                    "xe " + replacement.getLicensePlate() + " đã chạy chuyến này");
        }
        resourceLocks.lockVehicles(List.of(broken.getId(), replacementId));
        conflictChecker.ensureVehiclesFree(List.of(replacement), start, end, scheduleId);

        List<ScheduleVehicleAssignment> toSave = new ArrayList<>();
        rows.stream()
                .filter(a -> a.isActive() && a.getVehicle().getId().equals(broken.getId()))
                .forEach(a -> {
                    a.setStatus(AssignmentStatus.CANCELLED);
                    toSave.add(a);
                });
        // Dùng lại dòng cũ của xe thay nếu có (đã từng gán rồi bỏ)
        ScheduleVehicleAssignment row = rows.stream()
                .filter(a -> a.getVehicle().getId().equals(replacementId))
                .findFirst()
                .orElseGet(() -> ScheduleVehicleAssignment.builder().movingSchedule(schedule).vehicle(replacement).build());
        row.setStatus(AssignmentStatus.ASSIGNED);
        toSave.add(row);
        vehicleAssignmentRepository.saveAll(toSave);

        List<ScheduleStaffAssignment> moved = staffAssignmentRepository.findAllByMovingScheduleId(scheduleId).stream()
                .filter(a -> a.isActive() && a.getVehicle() != null && a.getVehicle().getId().equals(broken.getId()))
                .toList();
        moved.forEach(a -> a.setVehicle(replacement));
        staffAssignmentRepository.saveAll(moved);
        return replacement;
    }

    /**
     * Thay tài xế của xe: người cũ (nếu có) bị gỡ khỏi chuyến, người thay lái xe đó và nhận cờ Leader nếu người cũ là
     * Leader. Người thay phải là STAFF đang làm việc, chưa ở chuyến này, có bằng còn hạn và rảnh.
     */
    private Staff replaceDriver(MovingSchedule schedule, Vehicle vehicle, Long driverUserId,
                                LocalDateTime start, LocalDateTime end) {
        Integer scheduleId = schedule.getId();
        if (!staffLookupService.isActiveStaffWithRole(driverUserId, RoleCode.STAFF)) {
            throw new AppException(ErrorCode.ERR_MOVING_STAFF_INVALID, driverUserId);
        }
        Staff driver = staffLookupService.getReference(driverUserId);
        List<ScheduleStaffAssignment> rows = staffAssignmentRepository.findAllByMovingScheduleId(scheduleId);
        if (rows.stream().anyMatch(a -> a.isActive() && a.getStaff().getId().equals(driver.getId()))) {
            throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID, driver.getFullName() + " đã ở trong chuyến này");
        }
        ManagementMovingScheduleServiceImpl.ensureDriverLicense(driver, start.toLocalDate());
        resourceLocks.lockStaff(List.of(driver.getId()));
        conflictChecker.ensureStaffFree(List.of(driver), start, end, scheduleId);

        Optional<ScheduleStaffAssignment> oldDriver = rows.stream()
                .filter(a -> a.isActive() && a.getRole() == StaffAssignmentRole.DRIVER
                        && a.getVehicle() != null && Objects.equals(a.getVehicle().getId(), vehicle.getId()))
                .findFirst();
        boolean leader = oldDriver.map(ScheduleStaffAssignment::isLeader).orElse(false);
        List<ScheduleStaffAssignment> toSave = new ArrayList<>();
        oldDriver.ifPresent(a -> {
            a.setStatus(AssignmentStatus.CANCELLED);
            a.setLeader(false);
            toSave.add(a);
        });
        // Dùng lại dòng cũ của người thay nếu có, vì unique theo (chuyến, nhân viên)
        ScheduleStaffAssignment row = rows.stream()
                .filter(a -> a.getStaff().getId().equals(driver.getId()))
                .findFirst()
                .orElseGet(() -> ScheduleStaffAssignment.builder().movingSchedule(schedule).staff(driver).build());
        row.setRole(StaffAssignmentRole.DRIVER);
        row.setVehicle(vehicle);
        row.setLeader(leader);
        row.setStatus(AssignmentStatus.ASSIGNED);
        toSave.add(row);
        staffAssignmentRepository.saveAll(toSave);
        return driver;
    }

    private Optional<ScheduleVehicleAssignment> activeVehicleRow(Integer scheduleId, Integer vehicleId) {
        return vehicleAssignmentRepository.findAllByMovingScheduleId(scheduleId).stream()
                .filter(a -> a.isActive() && a.getVehicle().getId().equals(vehicleId))
                .findFirst();
    }

    private void requireAssigned(Integer scheduleId, Long userId) {
        staffAssignmentRepository.findByMovingScheduleIdAndStaffUserId(scheduleId, userId)
                .filter(ScheduleStaffAssignment::isActive)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_FORBIDDEN));
    }
}
