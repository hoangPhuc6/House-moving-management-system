package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.quotation.dto.response.HeldOrder;
import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.scheduling.dto.request.AvailabilityQuery;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingStaffAvailabilityResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.TripCapacity.VehicleLeft;
import com.example.house_moving_service.modules.scheduling.dto.response.TripCapacity;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import com.example.house_moving_service.modules.scheduling.entity.MovingSchedule;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.helper.PeakLoad;
import com.example.house_moving_service.modules.scheduling.helper.PeakLoad.Hold;
import com.example.house_moving_service.modules.scheduling.helper.TripActivity;
import com.example.house_moving_service.modules.scheduling.repository.MovingScheduleRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleStaffAssignmentRepository.StaffBusy;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository;
import com.example.house_moving_service.modules.scheduling.repository.ScheduleVehicleAssignmentRepository.VehicleBusy;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleQueryService;
import com.example.house_moving_service.modules.scheduling.service.TripCapacityService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Còn trống = nhỏ hơn trong hai số: (1) xe / người rảnh cả khung, (2) tổng xe / người trừ đi số bị giữ cùng lúc nhiều
 * nhất, tính cả chuyến đã gán lẫn đơn đã cọc chưa xếp. Lấy đỉnh thay vì cộng dồn vì hai đơn nối giờ nhau dùng chung được
 * một xe.
 */
@Service
@RequiredArgsConstructor
public class TripCapacityServiceImpl implements TripCapacityService {

    private final MovingScheduleQueryService movingScheduleQueryService;
    private final QuotationLookupService quotationLookupService;
    private final MovingScheduleRepository movingScheduleRepository;
    private final ScheduleVehicleAssignmentRepository vehicleAssignmentRepository;
    private final ScheduleStaffAssignmentRepository staffAssignmentRepository;
    private final VehicleTypeRepository vehicleTypeRepository;

    /** Phần xe và người một đơn đã cọc còn chờ xếp. */
    private record Pending(LocalDateTime start, LocalDateTime end, Map<Integer, Integer> vehicles, int drivers, int people) {
    }

    @Override
    @Transactional(readOnly = true)
    public List<TripCapacity> capacityOf(List<Window> windows, Integer excludeBookingId) {
        int excludeTrip = excludeBookingId == null ? TripActivity.NO_EXCLUDED_SCHEDULE
                : movingScheduleRepository.findScheduleIdByBookingId(excludeBookingId).orElse(TripActivity.NO_EXCLUDED_SCHEDULE);
        List<Pending> pending = quotationLookupService.findHeldOrders().stream()
                .filter(o -> !o.bookingId().equals(excludeBookingId) && o.startAt() != null)
                .map(this::pendingOf)
                .toList();
        return windows.stream().map(w -> capacity(w, excludeTrip, pending)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> findShortages(LocalDateTime start, TripNeeds needs, Integer excludeBookingId) {
        return findShortages(List.of(start), needs, excludeBookingId).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<List<String>> findShortages(List<LocalDateTime> starts, TripNeeds needs, Integer excludeBookingId) {
        Map<Integer, String> names = vehicleTypeRepository.findAllById(needs.vehicles().keySet()).stream()
                .collect(Collectors.toMap(VehicleType::getId, VehicleType::getName));
        return capacityOf(starts.stream().map(s -> new Window(s, needs.endFrom(s))).toList(), excludeBookingId).stream()
                .map(c -> c.shortagesFor(needs, names))
                .toList();
    }

    /** Đơn có thể đã lập chuyến và xếp dở: phần đã gán nằm trong truy vấn trùng lịch, ở đây chỉ còn phần thiếu. */
    private Pending pendingOf(HeldOrder order) {
        TripNeeds needs = order.needs();
        MovingSchedule trip = movingScheduleRepository.findByBookingId(order.bookingId()).orElse(null);
        if (trip == null) {
            return new Pending(order.startAt(), needs.endFrom(order.startAt()), needs.vehicles(), needs.trucks(), needs.people());
        }
        Map<Integer, Integer> vehicles = new LinkedHashMap<>(needs.vehicles());
        vehicleAssignmentRepository.findAllByMovingScheduleId(trip.getId()).stream()
                .filter(ScheduleVehicleAssignment::isActive)
                .forEach(a -> vehicles.computeIfPresent(a.getVehicle().getVehicleType().getId(), (id, n) -> Math.max(0, n - 1)));
        List<ScheduleStaffAssignment> staff = staffAssignmentRepository.findAllByMovingScheduleId(trip.getId()).stream()
                .filter(ScheduleStaffAssignment::isActive)
                .toList();
        int drivers = (int) staff.stream().filter(a -> a.getRole() == StaffAssignmentRole.DRIVER).count();
        return new Pending(trip.getScheduledStartAt(), trip.getScheduledEndAt(), vehicles,
                Math.max(0, needs.trucks() - drivers), Math.max(0, needs.people() - staff.size()));
    }

    private TripCapacity capacity(Window window, int excludeTrip, List<Pending> allPending) {
        LocalDateTime start = window.start();
        LocalDateTime end = window.end();
        AvailabilityQuery query = AvailabilityQuery.builder().start(start).end(end)
                .excludeScheduleId(excludeTrip == TripActivity.NO_EXCLUDED_SCHEDULE ? null : excludeTrip).build();
        List<Pending> pending = allPending.stream().filter(p -> p.start().isBefore(end) && p.end().isAfter(start)).toList();

        Map<Integer, List<VehicleResponse>> freeVehicles = movingScheduleQueryService.findAvailableVehicles(query).stream()
                .collect(Collectors.groupingBy(VehicleResponse::vehicleTypeId, TreeMap::new, Collectors.toList()));
        List<VehicleBusy> busyVehicles = vehicleAssignmentRepository.findBusy(start, end, excludeTrip);
        List<VehicleLeft> vehicles = new ArrayList<>();
        freeVehicles.forEach((typeId, free) -> {
            List<VehicleBusy> busy = busyVehicles.stream().filter(b -> Objects.equals(b.getVehicleTypeId(), typeId)).toList();
            List<Hold> holds = new ArrayList<>(busy.stream().map(b -> new Hold(b.getStartAt(), b.getEndAt(), 1)).toList());
            pending.forEach(p -> holds.add(new Hold(p.start(), p.end(), p.vehicles().getOrDefault(typeId, 0))));
            int busyCount = (int) busy.stream().map(VehicleBusy::getVehicleId).distinct().count();
            int available = left(free.size(), busyCount, holds, window);
            if (available > 0) {
                vehicles.add(new VehicleLeft(typeId, free.getFirst().vehicleTypeName(), free.getFirst().capacityTons(), available));
            }
        });

        List<MovingStaffAvailabilityResponse> staff = movingScheduleQueryService.findStaffAvailability(query);
        List<StaffBusy> busyStaff = staffAssignmentRepository.findBusy(start, end, excludeTrip);
        int people = leftStaff(staff, busyStaff, pending.stream().map(p -> new Hold(p.start(), p.end(), p.people())).toList(), window);
        int drivers = leftStaff(staff.stream().filter(TripCapacityServiceImpl::canDrive).toList(), busyStaff,
                pending.stream().map(p -> new Hold(p.start(), p.end(), p.drivers())).toList(), window);
        return new TripCapacity(vehicles, drivers, people, staff.size());
    }

    /** group: nhóm người đang đếm (cả đội, hoặc chỉ người có bằng lái). */
    private static int leftStaff(List<MovingStaffAvailabilityResponse> group, List<StaffBusy> busyStaff, List<Hold> pending,
                                 Window window) {
        int free = (int) group.stream().filter(MovingStaffAvailabilityResponse::available).count();
        Set<Long> onTrip = group.stream()
                .filter(s -> MovingStaffAvailabilityResponse.BUSY_MOVING.equals(s.busyReason()))
                .map(MovingStaffAvailabilityResponse::staffId)
                .collect(Collectors.toSet());
        List<Hold> holds = new ArrayList<>(pending);
        busyStaff.stream().filter(b -> onTrip.contains(b.getStaffId()))
                .forEach(b -> holds.add(new Hold(b.getStartAt(), b.getEndAt(), 1)));
        return left(free, onTrip.size(), holds, window);
    }

    private static int left(int free, int busy, List<Hold> holds, Window window) {
        return Math.max(0, Math.min(free, free + busy - PeakLoad.peak(holds, window.start(), window.end())));
    }

    private static boolean canDrive(MovingStaffAvailabilityResponse staff) {
        return staff.licenseClass() != null && !staff.licenseClass().isBlank();
    }
}
