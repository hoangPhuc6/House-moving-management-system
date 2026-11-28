package com.example.house_moving_service.modules.pricing.repository;

import com.example.house_moving_service.modules.pricing.entity.PricingSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PricingSettingsRepository extends JpaRepository<PricingSettings, Integer> {
}
