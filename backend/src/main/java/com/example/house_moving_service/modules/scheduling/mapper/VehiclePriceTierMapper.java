package com.example.house_moving_service.modules.scheduling.mapper;

import com.example.house_moving_service.modules.scheduling.dto.response.VehiclePriceTierResponse;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface VehiclePriceTierMapper {

    VehiclePriceTierResponse toResponse(VehiclePriceTier tier);

    List<VehiclePriceTierResponse> toResponses(List<VehiclePriceTier> tiers);
}
