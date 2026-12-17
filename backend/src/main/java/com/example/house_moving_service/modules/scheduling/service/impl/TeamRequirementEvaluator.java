package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.scheduling.dto.response.TeamRequirementResponse;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * So đội đã xếp với báo giá đang hiệu lực (bản ACCEPTED mới nhất của đơn):
 * <ul>
 *   <li>số xe từng loại = tổng quantity các dòng VEHICLE của loại đó;</li>
 *   <li>mỗi xe đúng 1 tài xế (DRIVER lái xe đó);</li>
 *   <li>tổng số người = max(quotations.workers, số xe): workers đã gồm tài xế, mỗi xe luôn cần 1 tài xế;</li>
 *   <li>đúng 1 Leader.</li>
 * </ul>
 * Chỉ tính các dòng phân công chưa CANCELLED.
 */
@Component
@RequiredArgsConstructor
class TeamRequirementEvaluator {

    private final QuotationLookupService quotationLookupService;
    private final VehicleTypeRepository vehicleTypeRepository;

    /** Đơn có báo giá ACCEPTED không (lập lịch cần biết số xe, số người). */
    boolean hasAcceptedQuote(Integer bookingId) {
        return quotationLookupService.findEffective(bookingId).isPresent();
    }

    TeamRequirementResponse evaluate(Integer bookingId, List<ScheduleVehicleAssignment> vehicleRows,
                                     List<ScheduleStaffAssignment> staffRows) {
        List<ScheduleVehicleAssignment> vehicles = vehicleRows.stream().filter(ScheduleVehicleAssignment::isActive).toList();
        List<ScheduleStaffAssignment> staff = staffRows.stream().filter(ScheduleStaffAssignment::isActive).toList();
        List<String> missing = new ArrayList<>();

        Optional<EffectiveQuotation> quote = quotationLookupService.findEffective(bookingId);
        if (quote.isEmpty()) {
            missing.add("Đơn chưa có báo giá đã chấp nhận");
            return TeamRequirementResponse.builder()
                    .complete(false)
                    .assignedWorkers(staff.size())
                    .vehicles(List.of())
                    .missing(missing)
                    .build();
        }

        // Số xe cần / đã xếp theo loại, sắp theo id loại xe
        Map<Integer, Integer> required = requiredVehicles(quote.get());
        Map<Integer, Integer> assigned = new TreeMap<>();
        for (ScheduleVehicleAssignment row : vehicles) {
            assigned.merge(row.getVehicle().getVehicleType().getId(), 1, Integer::sum);
        }
        TreeSet<Integer> typeIds = new TreeSet<>(required.keySet());
        typeIds.addAll(assigned.keySet());
        Map<Integer, VehicleType> types = vehicleTypeRepository.findAllById(typeIds).stream()
                .collect(Collectors.toMap(VehicleType::getId, Function.identity()));

        List<TeamRequirementResponse.VehicleTypeSlot> slots = new ArrayList<>();
        for (Integer typeId : typeIds) {
            int need = required.getOrDefault(typeId, 0);
            int have = assigned.getOrDefault(typeId, 0);
            String name = types.containsKey(typeId) ? types.get(typeId).getName() : "loại xe #" + typeId;
            slots.add(TeamRequirementResponse.VehicleTypeSlot.builder()
                    .vehicleTypeId(typeId).vehicleTypeName(name).required(need).assigned(have).build());
            if (have < need) {
                missing.add("Thiếu " + (need - have) + " " + name);
            } else if (have > need) {
                missing.add("Thừa " + (have - need) + " " + name + " so với báo giá");
            }
        }

        for (ScheduleVehicleAssignment row : vehicles) {
            Integer vehicleId = row.getVehicle().getId();
            boolean hasDriver = staff.stream().anyMatch(a -> a.getRole() == StaffAssignmentRole.DRIVER
                    && a.getVehicle() != null && Objects.equals(a.getVehicle().getId(), vehicleId));
            if (!hasDriver) {
                missing.add("Xe " + row.getVehicle().getLicensePlate() + " chưa có tài xế");
            }
        }

        int requiredPeople = requiredPeople(quote.get().workers(), required);
        if (staff.size() != requiredPeople) {
            missing.add("Cần " + requiredPeople + " người (gồm " + totalVehicles(required) + " tài xế), đã xếp "
                    + staff.size());
        }

        long leaders = staff.stream().filter(ScheduleStaffAssignment::isLeader).count();
        if (leaders != 1) {
            missing.add("Chuyến cần đúng 1 Leader");
        }

        return TeamRequirementResponse.builder()
                .complete(missing.isEmpty())
                .quotationId(quote.get().id())
                .requiredWorkers(requiredPeople)
                .assignedWorkers(staff.size())
                .vehicles(slots)
                .missing(missing)
                .build();
    }

    /**
     * Số người của đội: quotations.workers đã gồm tài xế, nhưng mỗi xe luôn cần 1 tài xế của công ty kể cả khi khách
     * chỉ thuê xe (workers = 0, tài xế chỉ lái, không tính tiền nhân công). Vì vậy đội = max(workers, số xe).
     * Ví dụ: 1 xe, workers 0 → 1 tài xế; 1 xe, workers 3 → 1 tài xế + 2 bốc xếp; 2 xe, workers 1 → 2 tài xế.
     */
    static int requiredPeople(Integer workers, Map<Integer, Integer> requiredVehicles) {
        return Math.max(workers != null ? workers : 0, totalVehicles(requiredVehicles));
    }

    static int totalVehicles(Map<Integer, Integer> requiredVehicles) {
        return requiredVehicles.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** Tổng quantity các dòng VEHICLE theo loại xe (số xe là số nguyên; làm tròn xuống nếu lỡ có phần lẻ). */
    static Map<Integer, Integer> requiredVehicles(EffectiveQuotation quote) {
        Map<Integer, Integer> required = new TreeMap<>();
        for (EffectiveQuotation.Line line : quote.lines()) {
            if (line.category() == QuoteItemCategory.VEHICLE && line.vehicleTypeId() != null && line.quantity() != null) {
                required.merge(line.vehicleTypeId(), line.quantity().intValue(), Integer::sum);
            }
        }
        return required;
    }
}
