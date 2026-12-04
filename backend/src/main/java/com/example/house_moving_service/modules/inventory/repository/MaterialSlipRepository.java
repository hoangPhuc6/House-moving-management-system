package com.example.house_moving_service.modules.inventory.repository;

import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

// Truy vấn và khóa phiếu viết ở D-02
@Repository
public interface MaterialSlipRepository extends JpaRepository<MaterialSlip, Integer> {
}
