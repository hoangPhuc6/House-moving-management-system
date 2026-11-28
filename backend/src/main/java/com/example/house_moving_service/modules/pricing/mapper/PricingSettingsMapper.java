package com.example.house_moving_service.modules.pricing.mapper;

import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.request.UpdatePricingSettingsRequest;
import com.example.house_moving_service.modules.pricing.dto.response.PricingSettingsResponse;
import com.example.house_moving_service.modules.pricing.entity.PricingSettings;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface PricingSettingsMapper {

    PricingSettingsResponse toResponse(PricingSettings settings);

    PricingSettingsSnapshot toSnapshot(PricingSettings settings);

    /** Chép giá trị mới từ request vào entity; id, người sửa, thời điểm sửa do service gán. */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "updatedBy", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void update(UpdatePricingSettingsRequest request, @MappingTarget PricingSettings settings);
}
