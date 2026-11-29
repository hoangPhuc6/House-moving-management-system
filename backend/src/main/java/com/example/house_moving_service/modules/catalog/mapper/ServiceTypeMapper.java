package com.example.house_moving_service.modules.catalog.mapper;

import com.example.house_moving_service.modules.catalog.dto.response.ServiceTypeResponse;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.entity.ServiceType;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

// Tiêm ServiceMapper qua constructor (thay vì @Autowired field) để test tạo được bằng new
@Mapper(componentModel = "spring", uses = ServiceMapper.class, injectionStrategy = InjectionStrategy.CONSTRUCTOR,
        unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ServiceTypeMapper {

    // Không kèm danh sách dịch vụ (trường services bị ẩn khỏi JSON).
    // Bỏ qua services để không nạp quan hệ lazy ServiceType.services.
    @Mapping(target = "services", ignore = true)
    ServiceTypeResponse toResponse(ServiceType type);

    // Kèm danh sách dịch vụ do nơi gọi tự lọc (ví dụ chỉ dịch vụ đang hoạt động), không lấy từ type.services
    @Mapping(target = "id", source = "type.id")
    @Mapping(target = "code", source = "type.code")
    @Mapping(target = "name", source = "type.name")
    @Mapping(target = "description", source = "type.description")
    @Mapping(target = "isActive", source = "type.isActive")
    @Mapping(target = "services", source = "activeServices")
    ServiceTypeResponse toResponse(ServiceType type, List<Service> activeServices);

    List<ServiceTypeResponse> toResponses(List<ServiceType> types);
}
