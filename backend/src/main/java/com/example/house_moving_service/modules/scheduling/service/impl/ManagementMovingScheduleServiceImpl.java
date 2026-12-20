package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.scheduling.config.MovingProperties;
import com.example.house_moving_service.modules.scheduling.dto.request.AssignStaffRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.AssignVehiclesRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateMovingScheduleRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.RescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.ManagementMovingScheduleResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.TeamRequirementResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.enums.VehicleStatus;
import com.example.house_moving_service.modules.scheduling.mapper.MovingScheduleMapper;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleRepository;
import com.example.house_moving_service.modules.scheduling.service.ManagementMovingScheduleService;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ManagementMovingScheduleServiceImpl implements ManagementMovingScheduleService {

    /** Đơn sửa được lịch / đội: đã cọc chờ xếp, hoặc đã xếp đủ nhưng đội chưa bắt đầu. */
    static final Set<BookingStatus> EDITABLE_BOOKING_STATUSES =
            EnumSet.of(BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED);

    static final String TAG_CREATE = "CREATE";
    static final String TAG_ASSIGN_VEHICLE = "ASSIGN_VEHICLE";
    static final String TAG_ASSIGN_STAFF = "ASSIGN_STAFF";
    static final String TAG_RESCHEDULE = "RESCHEDULE";

    private final MovingScheduleRepository movingScheduleRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final VehicleRepository vehicleRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final StaffLookupService staffLookupService;
    private final UserLookupService userLookupService;
    private final ResourceLocks resourceLocks;
    private final ResourceConflictChecker conflictChecker;
    private final TeamRequirementEvaluator teamEvaluator;
    private final MovingScheduleMapper movingScheduleMapper;
    private final MovingProperties movingProperties;
    private final Clock clock;

    // ===================================================================== lập lịch

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ManagementMovingScheduleResponse create(Integer bookingId, CreateMovingScheduleRequest request, Long actorUserId) {
        // Khóa đơn trước để không lập lịch song song với hủy đơn hoặc với một lần lập lịch khác
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        if (booking.status() != BookingStatus.QUOTED_PENDING_SCHEDULE) {
            throw new AppException(ErrorCode.ERR_MOVING_BOOKING_NOT_SCHEDULABLE, booking.status());
        }
        movingScheduleRepository.findByBookingId(bookingId).ifPresent(existing -> {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_EXISTS, existing.getId());
        });
        if (!teamEvaluator.hasAcceptedQuote(bookingId)) {
            throw new AppException(ErrorCode.ERR_MOVING_NO_ACCEPTED_QUOTE);
        }

        LocalDateTime start = request.getScheduledStartAt();
        LocalDateTime end = request.getScheduledEndAt();
        LocalDateTime now = LocalDateTime.now(clock);
        validateTimeRange(start, end, now);

        MovingSchedule schedule = MovingSchedule.builder()
                .booking(bookingWorkflowService.getReference(bookingId))
                .scheduledStartAt(start)
                .scheduledEndAt(end)
                .createdBy(actorUserId != null ? userLookupService.getUserReference(actorUserId) : null)
                .build();
        String note = request.getNote() != null && !request.getNote().isBlank() ? ". Ghi chú: " + request.getNote().trim() : "";
        schedule.appendNote(TAG_CREATE, actorUserId, "Lập lịch " + describeRange(start, end) + note, now);

        MovingSchedule saved = movingScheduleRepository.save(schedule);
        bookingAuditLogger.log(bookingId, actorUserId, MovingAuditAction.SCHEDULE_CREATED,
                "Chuyến #" + saved.getId() + ": " + describeRange(start, end));
        log.info("Moving schedule id: {} created for booking id: {} ({}) by user id: {}",
                saved.getId(), bookingId, describeRange(start, end), actorUserId);
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ManagementMovingScheduleResponse getDetail(Integer scheduleId) {
        return toResponse(movingScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId)));
    }

    @Override
    @Transactional(readOnly = true)
    public ManagementMovingScheduleResponse getByBooking(Integer bookingId) {
        return toResponse(movingScheduleRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, "đơn " + bookingId)));
    }

    // ===================================================================== xếp xe

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ManagementMovingScheduleResponse assignVehicles(Integer scheduleId, AssignVehiclesRequest request, Long actorUserId) {
        MovingSchedule schedule = loadEditable(scheduleId);
        List<Integer> vehicleIds = request.getVehicleIds();
        if (new HashSet<>(vehicleIds).size() != vehicleIds.size()) {
            throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID, "danh sách xe bị trùng");
        }

        resourceLocks.lockVehicles(vehicleIds);
        Map<Integer, Vehicle> vehicles = loadVehicles(vehicleIds);
        conflictChecker.ensureVehiclesFree(vehicles.values(), schedule.getScheduledStartAt(), schedule.getScheduledEndAt(),
                schedule.getId());

        // Ghi đè: hủy xe không còn trong danh sách, dùng lại dòng cũ nếu xe từng được xếp
        Set<Integer> wanted = new HashSet<>(vehicleIds);
        Map<Integer, ScheduleVehicleAssignment> existing = vehicleAssignmentRepository.findAllByMovingScheduleId(scheduleId).stream()
                .collect(Collectors.toMap(a -> a.getVehicle().getId(), Function.identity(), (a, b) -> a.isActive() ? a : b));
        List<ScheduleVehicleAssignment> toSave = new ArrayList<>();
        for (ScheduleVehicleAssignment row : existing.values()) {
            if (row.isActive() && !wanted.contains(row.getVehicle().getId())) {
                row.setStatus(AssignmentStatus.CANCELLED);
                toSave.add(row);
            }
        }
        for (Integer id : vehicleIds) {
            ScheduleVehicleAssignment row = existing.get(id);
            if (row == null) {
                toSave.add(ScheduleVehicleAssignment.builder()
                        .movingSchedule(schedule)
                        .vehicle(vehicles.get(id))
                        .status(AssignmentStatus.ASSIGNED)
                        .build());
            } else if (!row.isActive()) {
                row.setStatus(AssignmentStatus.ASSIGNED);
                toSave.add(row);
            }
        }
        vehicleAssignmentRepository.saveAll(toSave);

        // Tài xế của xe bị bỏ không còn xe để lái: gỡ khỏi chuyến (điều phối xếp lại người sau)
        List<String> removedDrivers = new ArrayList<>();
        List<ScheduleStaffAssignment> staffRows = staffAssignmentRepository.findAllByMovingScheduleId(scheduleId);
        for (ScheduleStaffAssignment row : staffRows) {
            if (row.isActive() && row.getRole() == StaffAssignmentRole.DRIVER
                    && (row.getVehicle() == null || !wanted.contains(row.getVehicle().getId()))) {
                row.setStatus(AssignmentStatus.CANCELLED);
                row.setLeader(false);
                removedDrivers.add(row.getStaff().getFullName());
            }
        }
        staffAssignmentRepository.saveAll(staffRows);

        String plates = vehicleIds.stream().map(id -> vehicles.get(id).getLicensePlate()).collect(Collectors.joining(", "));
        String detail = "Xếp xe: " + plates
                + (removedDrivers.isEmpty() ? "" : ". Gỡ tài xế của xe bị bỏ: " + String.join(", ", removedDrivers));
        afterTeamChange(schedule, actorUserId, TAG_ASSIGN_VEHICLE, detail);
        log.info("Moving schedule id: {} vehicles set to {} by user id: {}", scheduleId, vehicleIds, actorUserId);
        return toResponse(schedule);
    }

    // ===================================================================== xếp người

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ManagementMovingScheduleResponse assignStaff(Integer scheduleId, AssignStaffRequest request, Long actorUserId) {
        MovingSchedule schedule = loadEditable(scheduleId);
        List<AssignStaffRequest.Item> items = request.getAssignments();

        // Xe đang có trên chuyến: tài xế chỉ lái được các xe này
        Map<Integer, Vehicle> tripVehicles = vehicleAssignmentRepository.findAllByMovingScheduleId(scheduleId).stream()
                .filter(ScheduleVehicleAssignment::isActive)
                .map(ScheduleVehicleAssignment::getVehicle)
                .collect(Collectors.toMap(Vehicle::getId, Function.identity(), (a, b) -> a));
        validateStaffItems(items, tripVehicles);

        // Hồ sơ nhân viên theo tài khoản: phải là STAFF đang làm việc
        Map<Long, Staff> staffByUser = new LinkedHashMap<>();
        for (AssignStaffRequest.Item item : items) {
            if (!staffLookupService.isActiveStaffWithRole(item.getUserId(), RoleCode.STAFF)) {
                throw new AppException(ErrorCode.ERR_MOVING_STAFF_INVALID, item.getUserId());
            }
            staffByUser.put(item.getUserId(), staffLookupService.getReference(item.getUserId()));
        }
        LocalDate tripDay = schedule.getScheduledStartAt().toLocalDate();
        for (AssignStaffRequest.Item item : items) {
            if (item.getRole() == StaffAssignmentRole.DRIVER) {
                ensureDriverLicense(staffByUser.get(item.getUserId()), tripDay);
            }
        }
        // max_workers là số người bốc xếp tối đa, chưa tính tài xế (cùng cách tính với báo giá)
        long loaders = items.stream().filter(i -> i.getRole() == StaffAssignmentRole.LOADER).count();
        int seats = tripVehicles.values().stream()
                .mapToInt(v -> v.getVehicleType().getMaxWorkers() != null ? v.getVehicleType().getMaxWorkers() : 0)
                .sum();
        if (!tripVehicles.isEmpty() && loaders > seats) {
            throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID,
                    "các xe của chuyến chở tối đa " + seats + " người bốc xếp (chưa tính tài xế), đang xếp " + loaders);
        }

        resourceLocks.lockStaff(staffByUser.values().stream().map(Staff::getId).toList());
        conflictChecker.ensureStaffFree(staffByUser.values(), schedule.getScheduledStartAt(), schedule.getScheduledEndAt(),
                schedule.getId());

        Long leaderUserId = chooseLeader(items, tripVehicles);
        applyStaff(schedule, items, staffByUser, tripVehicles, leaderUserId);

        String summary = items.stream()
                .map(i -> staffByUser.get(i.getUserId()).getFullName() + " (" + i.getRole()
                        + (i.getVehicleId() != null ? " " + tripVehicles.get(i.getVehicleId()).getLicensePlate() : "")
                        + (Objects.equals(i.getUserId(), leaderUserId) ? ", Leader" : "") + ")")
                .collect(Collectors.joining(", "));
        afterTeamChange(schedule, actorUserId, TAG_ASSIGN_STAFF, "Xếp người: " + summary);
        log.info("Moving schedule id: {} staff set ({} people, leader user id: {}) by user id: {}",
                scheduleId, items.size(), leaderUserId, actorUserId);
        return toResponse(schedule);
    }

    /** Kiểm tra chéo danh sách người: không trùng, DRIVER lái xe của chuyến (mỗi xe 1 người), LOADER không có xe, tối đa 1 Leader. */
    static void validateStaffItems(List<AssignStaffRequest.Item> items, Map<Integer, Vehicle> tripVehicles) {
        Set<Long> users = new HashSet<>();
        Set<Integer> drivenVehicles = new HashSet<>();
        int leaders = 0;
        for (AssignStaffRequest.Item item : items) {
            if (!users.add(item.getUserId())) {
                throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID, "nhân viên #" + item.getUserId() + " bị trùng");
            }
            if (item.getRole() == StaffAssignmentRole.DRIVER) {
                if (item.getVehicleId() == null || !tripVehicles.containsKey(item.getVehicleId())) {
                    throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID,
                            "tài xế #" + item.getUserId() + " phải lái một xe đã xếp cho chuyến");
                }
                if (!drivenVehicles.add(item.getVehicleId())) {
                    throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID,
                            "xe " + tripVehicles.get(item.getVehicleId()).getLicensePlate() + " có hơn 1 tài xế");
                }
            } else if (item.getVehicleId() != null) {
                throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID,
                        "người bốc xếp #" + item.getUserId() + " không lái xe (bỏ vehicleId)");
            }
            if (item.isLeader()) {
                leaders++;
            }
        }
        if (leaders > 1) {
            throw new AppException(ErrorCode.ERR_MOVING_ASSIGNMENT_INVALID, "chỉ được chọn 1 Leader");
        }
    }

    /** Tài xế phải có hạng bằng và bằng còn hạn tới ngày chuyến chạy. */
    static void ensureDriverLicense(Staff staff, LocalDate tripDay) {
        boolean hasLicense = staff.getLicenseClass() != null && !staff.getLicenseClass().isBlank();
        boolean valid = staff.getLicenseExpiresAt() == null || !staff.getLicenseExpiresAt().isBefore(tripDay);
        if (!hasLicense || !valid) {
            throw new AppException(ErrorCode.ERR_MOVING_DRIVER_LICENSE, staff.getFullName());
        }
    }

    /**
     * Leader: người được đánh dấu; không ai được đánh dấu thì tài xế của xe lớn nhất (tải trọng cao nhất, cùng tải
     * thì xe có id nhỏ hơn); không có tài xế thì người đầu danh sách.
     */
    static Long chooseLeader(List<AssignStaffRequest.Item> items, Map<Integer, Vehicle> tripVehicles) {
        Comparator<AssignStaffRequest.Item> biggestVehicleFirst = Comparator
                .comparing((AssignStaffRequest.Item i) -> capacityOf(tripVehicles.get(i.getVehicleId())))
                .reversed()
                .thenComparing(AssignStaffRequest.Item::getVehicleId);
        return items.stream().filter(AssignStaffRequest.Item::isLeader).map(AssignStaffRequest.Item::getUserId).findFirst()
                .or(() -> items.stream()
                        .filter(i -> i.getRole() == StaffAssignmentRole.DRIVER)
                        .min(biggestVehicleFirst)
                        .map(AssignStaffRequest.Item::getUserId))
                .orElse(items.get(0).getUserId());
    }

    private static BigDecimal capacityOf(Vehicle vehicle) {
        BigDecimal tons = vehicle.getVehicleType() != null ? vehicle.getVehicleType().getCapacityTons() : null;
        return tons != null ? tons : BigDecimal.ZERO;
    }

    /** Ghi đè dòng phân công người; dùng lại dòng cũ vì unique theo (chuyến, nhân viên). */
    private void applyStaff(MovingSchedule schedule, List<AssignStaffRequest.Item> items, Map<Long, Staff> staffByUser,
                            Map<Integer, Vehicle> tripVehicles, Long leaderUserId) {
        Map<Long, ScheduleStaffAssignment> existing = staffAssignmentRepository.findAllByMovingScheduleId(schedule.getId()).stream()
                .collect(Collectors.toMap(a -> a.getStaff().getId(), Function.identity()));
        Map<Long, AssignStaffRequest.Item> wantedByStaff = new LinkedHashMap<>();
        items.forEach(i -> wantedByStaff.put(staffByUser.get(i.getUserId()).getId(), i));

        List<ScheduleStaffAssignment> toSave = new ArrayList<>();
        for (ScheduleStaffAssignment row : existing.values()) {
            if (row.isActive() && !wantedByStaff.containsKey(row.getStaff().getId())) {
                row.setStatus(AssignmentStatus.CANCELLED);
                row.setLeader(false);
                toSave.add(row);
            }
        }
        wantedByStaff.forEach((staffId, item) -> {
            ScheduleStaffAssignment row = existing.get(staffId);
            if (row == null) {
                row = ScheduleStaffAssignment.builder()
                        .movingSchedule(schedule)
                        .staff(staffByUser.get(item.getUserId()))
                        .build();
            }
            row.setRole(item.getRole());
            row.setVehicle(item.getVehicleId() != null ? tripVehicles.get(item.getVehicleId()) : null);
            row.setLeader(Objects.equals(item.getUserId(), leaderUserId));
            row.setStatus(AssignmentStatus.ASSIGNED);
            toSave.add(row);
        });
        staffAssignmentRepository.saveAll(toSave);
    }

    // ===================================================================== đổi giờ

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ManagementMovingScheduleResponse reschedule(Integer scheduleId, RescheduleMovingRequest request, Long actorUserId) {
        MovingSchedule schedule = loadEditable(scheduleId);
        LocalDateTime start = request.getScheduledStartAt();
        LocalDateTime end = request.getScheduledEndAt();
        LocalDateTime now = LocalDateTime.now(clock);
        validateTimeRange(start, end, now);
        if (start.equals(schedule.getScheduledStartAt()) && end.equals(schedule.getScheduledEndAt())) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "giờ mới trùng với giờ hiện tại của chuyến");
        }

        // Xe và người đang xếp phải còn rảnh ở khung giờ mới (bỏ qua chính chuyến này); tài xế còn hạn bằng
        List<Vehicle> vehicles = vehicleAssignmentRepository.findAllByMovingScheduleId(scheduleId).stream()
                .filter(ScheduleVehicleAssignment::isActive)
                .map(ScheduleVehicleAssignment::getVehicle)
                .toList();
        List<ScheduleStaffAssignment> staffRows = staffAssignmentRepository.findAllByMovingScheduleId(scheduleId).stream()
                .filter(ScheduleStaffAssignment::isActive)
                .toList();
        resourceLocks.lockVehicles(vehicles.stream().map(Vehicle::getId).toList());
        resourceLocks.lockStaff(staffRows.stream().map(a -> a.getStaff().getId()).toList());
        conflictChecker.ensureVehiclesFree(vehicles, start, end, scheduleId);
        conflictChecker.ensureStaffFree(staffRows.stream().map(ScheduleStaffAssignment::getStaff).toList(), start, end, scheduleId);
        staffRows.stream()
                .filter(a -> a.getRole() == StaffAssignmentRole.DRIVER)
                .forEach(a -> ensureDriverLicense(a.getStaff(), start.toLocalDate()));

        String before = describeRange(schedule.getScheduledStartAt(), schedule.getScheduledEndAt());
        schedule.setScheduledStartAt(start);
        schedule.setScheduledEndAt(end);
        String detail = before + " → " + describeRange(start, end) + ". Lý do: " + request.getReason().trim();
        schedule.appendNote(TAG_RESCHEDULE, actorUserId, detail, now);
        movingScheduleRepository.save(schedule);
        bookingAuditLogger.log(schedule.getBooking().getId(), actorUserId, MovingAuditAction.SCHEDULE_RESCHEDULED,
                "Chuyến #" + scheduleId + ": " + detail);
        log.info("Moving schedule id: {} rescheduled {} -> {} by user id: {}", scheduleId, before, describeRange(start, end), actorUserId);
        return toResponse(schedule);
    }

    // ===================================================================== dùng chung

    /**
     * Ghi nhật ký chuyến rồi so đội với báo giá: đủ thì đơn QUOTED_PENDING_SCHEDULE → ASSIGNED, thiếu lại thì
     * ASSIGNED → QUOTED_PENDING_SCHEDULE; trạng thái không đổi thì chỉ ghi nhật ký đơn TEAM_CHANGED.
     */
    private void afterTeamChange(MovingSchedule schedule, Long actorUserId, String tag, String detail) {
        schedule.appendNote(tag, actorUserId, detail, LocalDateTime.now(clock));
        movingScheduleRepository.save(schedule);

        Integer bookingId = schedule.getBooking().getId();
        TeamRequirementResponse team = teamEvaluator.evaluate(bookingId,
                vehicleAssignmentRepository.findAllByMovingScheduleId(schedule.getId()),
                staffAssignmentRepository.findAllByMovingScheduleId(schedule.getId()));
        BookingStatus status = bookingWorkflowService.getSnapshot(bookingId).status();
        String where = "Chuyến #" + schedule.getId() + ": ";
        if (team.complete() && status == BookingStatus.QUOTED_PENDING_SCHEDULE) {
            bookingWorkflowService.transitionStatus(bookingId, BookingStatus.ASSIGNED, actorUserId,
                    MovingAuditAction.TEAM_ASSIGNED, where + "đã xếp đủ xe và người. " + detail);
        } else if (!team.complete() && status == BookingStatus.ASSIGNED) {
            bookingWorkflowService.transitionStatus(bookingId, BookingStatus.QUOTED_PENDING_SCHEDULE, actorUserId,
                    MovingAuditAction.TEAM_INCOMPLETE, where + String.join("; ", team.missing()));
        } else {
            bookingAuditLogger.log(bookingId, actorUserId, MovingAuditAction.TEAM_CHANGED, where + detail);
        }
    }

    private Map<Integer, Vehicle> loadVehicles(List<Integer> vehicleIds) {
        Map<Integer, Vehicle> vehicles = vehicleRepository.findAllById(vehicleIds).stream()
                .collect(Collectors.toMap(Vehicle::getId, Function.identity()));
        for (Integer id : vehicleIds) {
            Vehicle vehicle = vehicles.get(id);
            if (vehicle == null) {
                throw new AppException(ErrorCode.ERR_VEHICLE_NOT_FOUND, id);
            }
            if (vehicle.getStatus() != VehicleStatus.ACTIVE) {
                throw new AppException(ErrorCode.ERR_MOVING_VEHICLE_UNAVAILABLE, vehicle.getLicensePlate() + " đã ngừng dùng");
            }
        }
        return vehicles;
    }

    private void validateTimeRange(LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        if (!end.isAfter(start)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "giờ kết thúc phải sau giờ bắt đầu");
        }
        if (!start.isAfter(now)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "giờ bắt đầu phải ở tương lai");
        }
        int maxHours = movingProperties.getMaxScheduleHours();
        if (Duration.between(start, end).compareTo(Duration.ofHours(maxHours)) > 0) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "một chuyến tối đa " + maxHours + " giờ");
        }
    }

    /**
     * Khóa dòng chuyến rồi dòng đơn (thứ tự chuyến → đơn, giống chuyển bước hiện trường). Sửa được khi đơn
     * QUOTED_PENDING_SCHEDULE / ASSIGNED và đội chưa bắt đầu (NOT_STARTED).
     */
    private MovingSchedule loadEditable(Integer scheduleId) {
        MovingSchedule schedule = movingScheduleRepository.findByIdForUpdate(scheduleId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MOVING_SCHEDULE_NOT_FOUND, scheduleId));
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(schedule.getBooking().getId());
        if (!EDITABLE_BOOKING_STATUSES.contains(booking.status())) {
            throw new AppException(ErrorCode.ERR_MOVING_BOOKING_NOT_SCHEDULABLE, booking.status());
        }
        if (schedule.currentFieldStage() != FieldStage.NOT_STARTED) {
            throw new AppException(ErrorCode.ERR_MOVING_INVALID_STATUS);
        }
        return schedule;
    }

    private static String describeRange(LocalDateTime start, LocalDateTime end) {
        return start.format(MovingSchedule.NOTE_TIME_FORMAT) + " → " + end.format(MovingSchedule.NOTE_TIME_FORMAT);
    }

    private ManagementMovingScheduleResponse toResponse(MovingSchedule schedule) {
        Integer bookingId = schedule.getBooking().getId();
        BookingSnapshot booking = bookingWorkflowService.getSnapshot(bookingId);
        List<Integer> ids = List.of(schedule.getId());
        List<ScheduleStaffAssignment> staff = staffAssignmentRepository.findAllWithStaffByScheduleIds(ids);
        List<ScheduleVehicleAssignment> vehicles = vehicleAssignmentRepository.findAllWithVehicleByScheduleIds(ids);
        return ManagementMovingScheduleResponse.builder()
                .bookingId(booking.id())
                .bookingCode(booking.bookingCode())
                .bookingStatus(booking.status())
                .schedule(movingScheduleMapper.toManagementTrip(schedule, staff, vehicles))
                .team(teamEvaluator.evaluate(bookingId, vehicles, staff))
                .build();
    }
}
