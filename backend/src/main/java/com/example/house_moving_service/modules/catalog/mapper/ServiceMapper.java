package com.example.house_moving_service.modules.catalog.mapper;

import com.example.house_moving_service.modules.catalog.dto.response.ServiceResponse;
import com.example.house_moving_service.modules.catalog.entity.Service;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

// MapStruct sinh class cài đặt lúc biên dịch; trường nào của response chưa được map thì build báo lỗi
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ServiceMapper {

    @Mapping(target = "serviceTypeId", source = "serviceType.id")
    @Mapping(target = "serviceTypeName", source = "serviceType.name")
    ServiceResponse toResponse(Service service);

    List<ServiceResponse> toResponses(List<Service> services);
}
