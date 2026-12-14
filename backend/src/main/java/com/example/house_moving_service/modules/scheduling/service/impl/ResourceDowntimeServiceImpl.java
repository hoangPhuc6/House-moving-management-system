package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateResourceDowntimeRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ResourceDowntimeFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateResourceDowntimeRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.ResourceDowntimeResponse;
import com.example.house_moving_service.modules.scheduling.entity.ResourceDowntime;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeReason;
import com.example.house_moving_service.modules.scheduling.enums.DowntimeTarget;
import com.example.house_moving_service.modules.scheduling.repository.ResourceDowntimeRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.VehicleRepository;
import com.example.house_moving_service.modules.scheduling.service.ResourceDowntimeService;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceDowntimeServiceImpl implements ResourceDowntimeService {

    // Một lần nghỉ tối đa 1 năm: chặn gõ nhầm năm (vd 2026 → 2062)
    static final int MAX_DAYS = 366;
    static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("fromDate"), Sort.Order.desc("id"));

    private final ResourceDowntimeRepository downtimeRepository;
    private final VehicleRepository vehicleRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final StaffLookupService staffLookupService;
    private final ResourceLocks resourceLocks;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResourceDowntimeResponse create(CreateResourceDowntimeRequest request, Long actorUserId) {
        validateReason(request.getTarget(), request.getReason());
        validateDates(request.getFromDate(), request.getToDate());

        ResourceDowntime downtime = ResourceDowntime.builder()
                .target(request.getTarget())
                .reason(request.getReason())
                .fromDate(request.getFromDate())
                .toDate(request.getToDate())
                .note(trimToNull(request.getNote()))
                .createdBy(actorUserId)
                .build();
        if (request.getTarget() == DowntimeTarget.VEHICLE) {
            if (request.getVehicleId() == null || request.getStaffUserId() != null) {
                throw new AppException(ErrorCode.ERR_DOWNTIME_INVALID, "lịch nghỉ của xe chỉ truyền vehicleId");
            }
            downtime.setVehicle(vehicleRepository.findById(request.getVehicleId())
                    .orElseThrow(() -> new AppException(ErrorCode.ERR_VEHICLE_NOT_FOUND, request.getVehicleId())));
        } else {
            if (request.getStaffUserId() == null || request.getVehicleId() != null) {
                throw new AppException(ErrorCode.ERR_DOWNTIME_INVALID, "lịch nghỉ của nhân viên chỉ truyền staffUserId");
            }
            if (staffLookupService.findStaffId(request.getStaffUserId()).isEmpty()) {
                throw new AppException(ErrorCode.ERR_MOVING_STAFF_INVALID, request.getStaffUserId());
            }
            downtime.setStaff(staffLookupService.getReference(request.getStaffUserId()));
        }

        lockAndEnsureNoTrip(downtime);
        ResourceDowntime saved = downtimeRepository.save(downtime);
        log.info("Resource downtime id: {} created ({} {} {} → {}) by user id: {}", saved.getId(), saved.getTarget(),
                saved.getReason(), saved.getFromDate(), saved.getToDate(), actorUserId);
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ResourceDowntimeResponse> search(ResourceDowntimeFilterRequest filter, Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), DEFAULT_SORT);
        return PageResponse.from(downtimeRepository.findAll(spec(filter), sorted).map(this::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public ResourceDowntimeResponse getById(Integer id) {
        return toResponse(findOrThrow(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResourceDowntimeResponse update(Integer id, UpdateResourceDowntimeRequest request) {
        ResourceDowntime downtime = findOrThrow(id);
        validateReason(downtime.getTarget(), request.getReason());
        validateDates(request.getFromDate(), request.getToDate());

        downtime.setReason(request.getReason());
        downtime.setFromDate(request.getFromDate());
        downtime.setToDate(request.getToDate());
        downtime.setNote(trimToNull(request.getNote()));
        lockAndEnsureNoTrip(downtime);

        ResourceDowntime saved = downtimeRepository.save(downtime);
        log.info("Resource downtime id: {} updated to {} → {}", id, saved.getFromDate(), saved.getToDate());
        return toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Integer id) {
        downtimeRepository.delete(findOrThrow(id));
        log.info("Resource downtime id: {} deleted", id);
    }

    /**
     * Khóa xe / người rồi kiểm tra không còn chuyến chưa bàn giao nào giao với khoảng ngày nghỉ (từ 00:00 ngày đầu tới
     * hết ngày cuối). Có thì từ chối kèm mã các đơn để điều phối đổi xe / người của chuyến trước.
     */
    private void lockAndEnsureNoTrip(ResourceDowntime downtime) {
        LocalDateTime start = downtime.getFromDate().atStartOfDay();
        LocalDateTime end = downtime.getToDate().plusDays(1).atStartOfDay();
        List<String> bookingCodes;
        if (downtime.getTarget() == DowntimeTarget.VEHICLE) {
            Integer vehicleId = downtime.getVehicle().getId();
            resourceLocks.lockVehicles(List.of(vehicleId));
            bookingCodes = vehicleAssignmentRepository.findActiveBookingCodesOfVehicle(vehicleId, start, end);
        } else {
            Long staffId = downtime.getStaff().getId();
            resourceLocks.lockStaff(List.of(staffId));
            bookingCodes = staffAssignmentRepository.findActiveBookingCodesOfStaff(staffId, start, end);
        }
        if (!bookingCodes.isEmpty()) {
            throw new AppException(ErrorCode.ERR_DOWNTIME_CONFLICT, String.join(", ", bookingCodes));
        }
    }

    private static void validateReason(DowntimeTarget target, DowntimeReason reason) {
        if (!reason.appliesTo(target)) {
            throw new AppException(ErrorCode.ERR_DOWNTIME_INVALID,
                    "lý do " + reason + " không dùng cho " + (target == DowntimeTarget.VEHICLE ? "xe" : "nhân viên"));
        }
    }

    private static void validateDates(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new AppException(ErrorCode.ERR_DOWNTIME_INVALID, "ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        if (from.plusDays(MAX_DAYS).isBefore(to)) {
            throw new AppException(ErrorCode.ERR_DOWNTIME_INVALID, "một lần nghỉ tối đa " + MAX_DAYS + " ngày");
        }
    }

    private ResourceDowntime findOrThrow(Integer id) {
        return downtimeRepository.findWithResourceById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_DOWNTIME_NOT_FOUND, id));
    }

    private static Specification<ResourceDowntime> spec(ResourceDowntimeFilterRequest filter) {
        return (root, query, cb) -> {
            // Fetch xe / nhân viên khi không phải count query để map response không bị N+1
            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("vehicle", JoinType.LEFT);
                root.fetch("staff", JoinType.LEFT);
            }
            if (filter == null) {
                return cb.conjunction();
            }
            List<Predicate> predicates = new ArrayList<>();
            if (filter.getTarget() != null) {
                predicates.add(cb.equal(root.get("target"), filter.getTarget()));
            }
            if (filter.getReason() != null) {
                predicates.add(cb.equal(root.get("reason"), filter.getReason()));
            }
            if (filter.getVehicleId() != null) {
                predicates.add(cb.equal(root.get("vehicle").get("id"), filter.getVehicleId()));
            }
            if (filter.getStaffUserId() != null) {
                predicates.add(cb.equal(root.get("staff").get("userId"), filter.getStaffUserId()));
            }
            // Lịch nghỉ giao với [from, to]
            if (filter.getFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("toDate"), filter.getFrom()));
            }
            if (filter.getTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("fromDate"), filter.getTo()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private ResourceDowntimeResponse toResponse(ResourceDowntime d) {
        Vehicle vehicle = d.getVehicle();
        Staff staff = d.getStaff();
        return ResourceDowntimeResponse.builder()
                .id(d.getId())
                .target(d.getTarget())
                .vehicleId(vehicle != null ? vehicle.getId() : null)
                .licensePlate(vehicle != null ? vehicle.getLicensePlate() : null)
                .staffId(staff != null ? staff.getId() : null)
                .staffUserId(staff != null ? staff.getUserId() : null)
                .staffName(staff != null ? staff.getFullName() : null)
                .reason(d.getReason())
                .fromDate(d.getFromDate())
                .toDate(d.getToDate())
                .note(d.getNote())
                .createdBy(d.getCreatedBy())
                .createdAt(d.getCreatedAt())
                .build();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
