package com.example.house_moving_service.modules.scheduling.repository;

import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface VehiclePriceTierRepository extends JpaRepository<VehiclePriceTier, Integer> {

    List<VehiclePriceTier> findAllByVehicleTypeIdOrderByFromKmAsc(Integer vehicleTypeId);

    /** Bậc của nhiều loại xe trong 1 câu truy vấn (tránh mỗi loại xe một câu). */
    List<VehiclePriceTier> findAllByVehicleTypeIdInOrderByFromKmAsc(Collection<Integer> vehicleTypeIds);

    /**
     * Xóa ngay bằng một câu DELETE, không đợi flush.
     * Hibernate flush INSERT trước DELETE, nên nếu dùng deleteAll() rồi saveAll() thì bậc mới
     * trùng from_km với bậc cũ sẽ vi phạm unique index (vehicle_type_id, from_km).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM VehiclePriceTier t WHERE t.vehicleType.id = :vehicleTypeId")
    int deleteAllByVehicleTypeId(@Param("vehicleTypeId") Integer vehicleTypeId);
}
