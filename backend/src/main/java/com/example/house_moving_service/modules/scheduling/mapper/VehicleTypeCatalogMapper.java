package com.example.house_moving_service.modules.scheduling.mapper;

import com.example.house_moving_service.modules.scheduling.dto.response.VehicleTypeCatalogResponse;
import com.example.house_moving_service.modules.scheduling.entity.VehiclePriceTier;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = "spring", uses = VehiclePriceTierMapper.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface VehicleTypeCatalogMapper {

    @Mapping(target = "id", source = "type.id")
    @Mapping(target = "name", source = "type.name")
    @Mapping(target = "description", source = "type.description")
    @Mapping(target = "capacityTons", source = "type.capacityTons")
    @Mapping(target = "minFare", source = "type.minFare")
    @Mapping(target = "outOfAreaPricePerKm", source = "type.outOfAreaPricePerKm")
    @Mapping(target = "maxWorkers", source = "type.maxWorkers")
    @Mapping(target = "priceTiers", source = "tiers")
    VehicleTypeCatalogResponse toResponse(VehicleType type, List<VehiclePriceTier> tiers);
}
