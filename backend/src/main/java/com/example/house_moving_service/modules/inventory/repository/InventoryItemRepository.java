package com.example.house_moving_service.modules.inventory.repository;

import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryItemRepository extends JpaRepository<InventoryItem, Integer>,
        JpaSpecificationExecutor<InventoryItem> {

    // Khóa dòng (SELECT ... FOR UPDATE) để hai thao tác đổi tồn không ghi đè nhau. Chỉ InventoryLedger gọi;
    // nhiều món trong một request thì khóa theo id tăng dần
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM InventoryItem i WHERE i.id = :id")
    Optional<InventoryItem> findByIdForUpdate(@Param("id") Integer id);

    // service_id là UNIQUE: một dịch vụ chỉ gắn với một hàng kho
    boolean existsByServiceId(Integer serviceId);

    boolean existsByServiceIdAndIdNot(Integer serviceId, Integer id);

    // Hàng kho gắn với các dịch vụ (vật tư trên báo giá → hàng kho), mỗi dịch vụ tối đa một hàng
    List<InventoryItem> findAllByServiceIdIn(Collection<Integer> serviceIds);

    // Hàng đang hoạt động có tồn < tồn tối thiểu, thiếu nhiều nhất trước
    @Query("SELECT i FROM InventoryItem i LEFT JOIN FETCH i.service "
            + "WHERE i.isActive = true AND i.stock < i.minStock "
            + "ORDER BY (i.minStock - i.stock) DESC, i.name ASC, i.id ASC")
    List<InventoryItem> findActiveLowStock();
}
