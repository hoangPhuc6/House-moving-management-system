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
 *   <li>số người bốc xếp (LOADER, chưa tính tài xế) = quotations.workers, nếu báo giá có ghi;</li>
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
        int loaders = (int) staff.stream().filter(a -> a.getRole() == StaffAssignmentRole.LOADER).count();
        List<String> missing = new ArrayList<>();

        Optional<EffectiveQuotation> quote = quotationLookupService.findEffective(bookingId);
        if (quote.isEmpty()) {
            missing.add("Đơn chưa có báo giá đã chấp nhận");
            return TeamRequirementResponse.builder()
                    .complete(false)
                    .assignedWorkers(loaders)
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

        Integer workers = quote.get().workers();
        if (workers != null && loaders != workers) {
            missing.add("Cần " + workers + " người bốc xếp (chưa tính tài xế), đã xếp " + loaders);
        }

        long leaders = staff.stream().filter(ScheduleStaffAssignment::isLeader).count();
        if (leaders != 1) {
            missing.add("Chuyến cần đúng 1 Leader");
        }

        return TeamRequirementResponse.builder()
                .complete(missing.isEmpty())
                .quotationId(quote.get().id())
                .requiredWorkers(workers)
                .assignedWorkers(loaders)
                .vehicles(slots)
                .missing(missing)
                .build();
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
