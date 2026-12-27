package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Xe và người còn nhận thêm được trong một khung giờ, đã chừa phần của các đơn đã cọc chưa xếp đội.
 *
 * @param vehicles   số xe còn theo loại; loại không còn xe nào thì không có trong danh sách
 * @param drivers    số người có bằng lái còn trống
 * @param staff      số nhân viên hiện trường còn trống, gồm cả tài xế
 * @param totalStaff số nhân viên hiện trường đang làm
 */
public record TripCapacity(List<VehicleLeft> vehicles, int drivers, int staff, int totalStaff) {

    public record VehicleLeft(Integer vehicleTypeId, String vehicleTypeName, BigDecimal capacityTons, int available) {
    }

    /** Những gì còn thiếu so với nhu cầu, rỗng = đủ. typeNames: tên loại xe theo id, để ghi câu báo. */
    public List<String> shortagesFor(TripNeeds needs, Map<Integer, String> typeNames) {
        List<String> shortages = new ArrayList<>();
        needs.vehicles().forEach((typeId, need) -> {
            int have = vehicles.stream().filter(v -> v.vehicleTypeId().equals(typeId)).mapToInt(VehicleLeft::available).sum();
            if (have < need) {
                shortages.add(typeNames.getOrDefault(typeId, "loại xe #" + typeId) + " cần " + need + ", còn " + have);
            }
        });
        if (drivers < needs.trucks()) {
            shortages.add("tài xế cần " + needs.trucks() + ", còn " + drivers);
        }
        if (staff < needs.people()) {
            shortages.add("nhân viên cần " + needs.people() + ", còn " + staff);
        }
        return shortages;
    }
}
