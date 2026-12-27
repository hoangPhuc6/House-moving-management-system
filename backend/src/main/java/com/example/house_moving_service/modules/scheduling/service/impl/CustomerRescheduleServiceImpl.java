package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.booking.dto.response.BookingSnapshot;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.scheduling.dto.request.CustomerRescheduleMovingRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ManagementRescheduleBookingRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.CustomerRescheduleMovingResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.service.CustomerRescheduleService;
import com.example.house_moving_service.modules.scheduling.service.TripCapacityService;
import com.example.house_moving_service.modules.scheduling.util.MovingAuditAction;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.service.SurveyLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class CustomerRescheduleServiceImpl implements CustomerRescheduleService {

    private static final Set<BookingStatus> ALLOWED = EnumSet.of(BookingStatus.NEW_PENDING_SURVEY,
            BookingStatus.PENDING_REVIEW, BookingStatus.SURVEYED_PENDING_CONFIRM, BookingStatus.QUOTED_PENDING_SCHEDULE,
            BookingStatus.ASSIGNED);
    /** Đã cọc: giờ mới phải còn xe, nếu không khách mất chuyến đã giữ. */
    private static final Set<BookingStatus> COMMITTED = EnumSet.of(BookingStatus.QUOTED_PENDING_SCHEDULE, BookingStatus.ASSIGNED);
    private static final Set<SurveyStatus> OPEN_SURVEY = EnumSet.of(SurveyStatus.PENDING, SurveyStatus.ASSIGNED);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final MovingScheduleRepository movingScheduleRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final BookingAuditLogger bookingAuditLogger;
    private final SurveyLookupService surveyLookupService;
    private final PricingSettingsProvider pricingSettingsProvider;
    private final ResourceLocks resourceLocks;
    private final ResourceConflictChecker conflictChecker;
    private final TripCapacityService tripCapacityService;
    private final QuotationLookupService quotationLookupService;
    private final Clock clock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerRescheduleMovingResponse reschedule(Integer bookingId, CustomerRescheduleMovingRequest request,
                                                       Long customerUserId) {
        // Chủ đơn trước (không khóa), rồi khóa chuyến → đơn như mọi thao tác khác
        BookingSnapshot owner = bookingWorkflowService.getSnapshot(bookingId);
        if (owner.customerUserId() == null || !owner.customerUserId().equals(customerUserId)) {
            throw new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN);
        }
        return move(bookingId, request.getStartAt(), request.getReason(), customerUserId, Mover.CUSTOMER);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerRescheduleMovingResponse rescheduleByManagement(Integer bookingId,
                                                                   ManagementRescheduleBookingRequest request,
                                                                   Long staffUserId) {
        return move(bookingId, request.getStartAt(), request.getReason(), staffUserId, Mover.COORDINATOR);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerRescheduleMovingResponse rescheduleBySurveyor(Integer bookingId, ManagementRescheduleBookingRequest request,
                                                                 Long surveyorUserId) {
        return move(bookingId, request.getStartAt(), request.getReason(), surveyorUserId, Mover.SURVEYOR);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> findShortagesAt(Integer bookingId, LocalDateTime startAt) {
        return quotationLookupService.findTripNeeds(bookingId)
                .map(needs -> tripCapacityService.findShortages(startAt, needs, bookingId))
                .orElse(List.of());
    }

    /** Ai dời, tên ghi trong nhật ký đơn. */
    private enum Mover {
        CUSTOMER("Khách"), COORDINATOR("Điều phối"), SURVEYOR("Nhân viên khảo sát");

        private final String label;

        Mover(String label) {
            this.label = label;
        }
    }

    private CustomerRescheduleMovingResponse move(Integer bookingId, LocalDateTime startAt, String rawReason,
                                                  Long actorUserId, Mover mover) {
        boolean byCustomer = mover == Mover.CUSTOMER;
        MovingSchedule trip = movingScheduleRepository.findScheduleIdByBookingId(bookingId)
                .flatMap(movingScheduleRepository::findByIdForUpdate)
                .orElse(null);
        BookingSnapshot booking = bookingWorkflowService.lockForUpdate(bookingId);
        boolean started = trip != null && trip.currentFieldStage() != FieldStage.NOT_STARTED;
        // Điều phối vừa lập chuyến trong lúc chờ khóa: khách bấm lại sẽ thấy chuyến
        boolean tripJustCreated = trip == null && movingScheduleRepository.existsByBookingId(bookingId);
        if (!ALLOWED.contains(booking.status()) || started || tripJustCreated) {
            throw new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS);
        }

        LocalDateTime current = trip != null ? trip.getScheduledStartAt() : booking.desiredStartAt();
        LocalDateTime start = startAt.withSecond(0).withNano(0);
        validate(bookingId, current, start, byCustomer);
        if (byCustomer && COMMITTED.contains(booking.status()) && !findShortagesAt(bookingId, start).isEmpty()) {
            throw new AppException(ErrorCode.ERR_BOOKING_SLOT_FULL);
        }

        String who = mover.label;
        boolean teamReleased = trip != null && moveTrip(trip, bookingId, start, actorUserId, who);
        bookingWorkflowService.changeDesiredStart(bookingId, start);
        String reason = rawReason != null && !rawReason.isBlank() ? ". Lý do: " + rawReason.trim() : "";
        bookingAuditLogger.log(bookingId, actorUserId, MovingAuditAction.SCHEDULE_RESCHEDULED,
                who + " dời lịch: " + current.format(TIME) + " → " + start.format(TIME) + reason);
        if (teamReleased && booking.status() == BookingStatus.ASSIGNED) {
            bookingWorkflowService.transitionStatus(bookingId, BookingStatus.QUOTED_PENDING_SCHEDULE, actorUserId,
                    MovingAuditAction.TEAM_INCOMPLETE, "Đội đã xếp bận ở giờ mới, chờ Điều phối xếp lại xe và người");
        }
        log.info("{} user id: {} moved booking id: {} from {} to {} (team released = {})", byCustomer ? "Customer" : "Staff", actorUserId, bookingId,
                current, start, teamReleased);
        return new CustomerRescheduleMovingResponse(bookingId, start, teamReleased);
    }

    private void validate(Integer bookingId, LocalDateTime current, LocalDateTime start, boolean byCustomer) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime earliest = now.plusHours(lockHours());
        if (byCustomer && current.isBefore(earliest)) {
            throw new AppException(ErrorCode.ERR_MOVING_RESCHEDULE_TOO_LATE, lockHours());
        }
        if (start.isEqual(current)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "giờ mới trùng với giờ hiện tại");
        }
        // Điều phối gọi khách rồi mới đổi nên không vướng mốc giờ, kể cả khi giờ đi cũ đã qua
        if (!byCustomer && !start.isAfter(now)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME, "giờ mới phải ở tương lai");
        }
        if (byCustomer && start.isBefore(earliest)) {
            throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME,
                    "giờ mới phải cách hiện tại ít nhất " + lockHours() + " giờ");
        }
        surveyLookupService.findLatestSurvey(bookingId)
                .filter(s -> OPEN_SURVEY.contains(s.status()) && s.surveyDate() != null)
                .filter(s -> !s.surveyDate().isBefore(start.toLocalDate()))
                .ifPresent(s -> {
                    throw new AppException(ErrorCode.ERR_MOVING_SCHEDULE_INVALID_TIME,
                            "ngày chuyển phải sau ngày khảo sát " + s.surveyDate().format(DAY) + ", hãy đổi lịch khảo sát trước");
                });
    }

    private int lockHours() {
        return pricingSettingsProvider.get().rescheduleLockHours();
    }

    /** Dời chuyến, giữ thời lượng. Trả true nếu phải trả xe và người đã xếp. */
    private boolean moveTrip(MovingSchedule trip, Integer bookingId, LocalDateTime start, Long actorUserId, String who) {
        LocalDateTime end = start.plus(Duration.between(trip.getScheduledStartAt(), trip.getScheduledEndAt()));
        LocalDateTime now = LocalDateTime.now(clock);
        List<Vehicle> vehicles = vehicleAssignmentRepository.findAllByMovingScheduleId(trip.getId()).stream()
                .filter(ScheduleVehicleAssignment::isActive)
                .map(ScheduleVehicleAssignment::getVehicle)
                .toList();
        List<ScheduleStaffAssignment> staff = staffAssignmentRepository.findAllByMovingScheduleId(trip.getId()).stream()
                .filter(ScheduleStaffAssignment::isActive)
                .toList();
        boolean hasTeam = !vehicles.isEmpty() || !staff.isEmpty();
        boolean release = hasTeam && !teamFree(trip.getId(), vehicles, staff, start, end);

        trip.appendNote(ManagementMovingScheduleServiceImpl.TAG_RESCHEDULE, actorUserId, who + " dời lịch: "
                + trip.getScheduledStartAt().format(MovingSchedule.NOTE_TIME_FORMAT) + " → "
                + start.format(MovingSchedule.NOTE_TIME_FORMAT) + (release ? ". Đội cũ bận ở giờ mới nên được trả" : ""), now);
        trip.setScheduledStartAt(start);
        trip.setScheduledEndAt(end);
        movingScheduleRepository.saveAndFlush(trip);
        if (release) {
            movingScheduleRepository.cancelStaffAssignmentsOfBooking(bookingId, now);
            movingScheduleRepository.cancelVehicleAssignmentsOfBooking(bookingId, now);
        }
        return release;
    }

    private boolean teamFree(Integer tripId, List<Vehicle> vehicles, List<ScheduleStaffAssignment> staff,
                             LocalDateTime start, LocalDateTime end) {
        resourceLocks.lockVehicles(vehicles.stream().map(Vehicle::getId).toList());
        resourceLocks.lockStaff(staff.stream().map(a -> a.getStaff().getId()).toList());
        try {
            conflictChecker.ensureVehiclesFree(vehicles, start, end, tripId);
            conflictChecker.ensureStaffFree(staff.stream().map(ScheduleStaffAssignment::getStaff).toList(), start, end, tripId);
        } catch (AppException e) {
            log.info("Team of schedule id: {} is busy at the new time: {}", tripId, e.getMessage());
            return false;
        }
        LocalDate day = start.toLocalDate();
        return staff.stream()
                .filter(a -> a.getRole() == StaffAssignmentRole.DRIVER)
                .allMatch(a -> a.getStaff().getLicenseExpiresAt() != null && !a.getStaff().getLicenseExpiresAt().isBefore(day));
    }
}
