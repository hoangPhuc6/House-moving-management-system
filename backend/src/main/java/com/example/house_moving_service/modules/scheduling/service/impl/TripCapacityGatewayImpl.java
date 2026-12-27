package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.booking.service.TripCapacityGateway;
import com.example.house_moving_service.modules.scheduling.dto.request.AvailabilityQuery;
import com.example.house_moving_service.modules.scheduling.dto.response.MovingStaffAvailabilityResponse;
import com.example.house_moving_service.modules.scheduling.dto.response.VehicleResponse;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import com.example.house_moving_service.modules.scheduling.service.MovingScheduleQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Đếm xe rảnh từng loại, tài xế và nhân viên rảnh bằng đúng truy vấn của màn hình xếp đội. */
@Service
@RequiredArgsConstructor
public class TripCapacityGatewayImpl implements TripCapacityGateway {

    private final MovingScheduleQueryService movingScheduleQueryService;
    private final VehicleTypeRepository vehicleTypeRepository;

    @Override
    @Transactional(readOnly = true)
    public List<String> findShortages(LocalDateTime start, LocalDateTime end, Map<Integer, Integer> vehicles, int workers) {
        AvailabilityQuery window = AvailabilityQuery.builder().start(start).end(end).build();
        Map<Integer, Long> free = movingScheduleQueryService.findAvailableVehicles(window).stream()
                .collect(Collectors.groupingBy(VehicleResponse::vehicleTypeId, Collectors.counting()));
        Map<Integer, VehicleType> types = vehicleTypeRepository.findAllById(vehicles.keySet()).stream()
                .collect(Collectors.toMap(VehicleType::getId, Function.identity()));

        List<String> shortages = new ArrayList<>();
        vehicles.forEach((typeId, need) -> {
            long have = free.getOrDefault(typeId, 0L);
            if (have < need) {
                String name = types.containsKey(typeId) ? types.get(typeId).getName() : "loại xe #" + typeId;
                shortages.add(name + " cần " + need + ", còn " + have);
            }
        });

        List<MovingStaffAvailabilityResponse> staff = movingScheduleQueryService.findStaffAvailability(window).stream()
                .filter(MovingStaffAvailabilityResponse::available)
                .toList();
        int trucks = vehicles.values().stream().mapToInt(Integer::intValue).sum();
        long drivers = staff.stream().filter(s -> s.licenseClass() != null && !s.licenseClass().isBlank()).count();
        if (drivers < trucks) {
            shortages.add("tài xế cần " + trucks + ", còn " + drivers);
        }
        int people = Math.max(workers, trucks);
        if (staff.size() < people) {
            shortages.add("nhân viên cần " + people + ", còn " + staff.size());
        }
        return shortages;
    }
}
