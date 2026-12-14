package com.example.house_moving_service.modules.catalog.service;

import com.example.house_moving_service.modules.catalog.dto.request.CreateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceActiveRequest;
import com.example.house_moving_service.modules.catalog.dto.response.ServiceResponse;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.entity.ServiceType;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceRequest;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.catalog.enums.SystemServiceCode;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.catalog.mapper.ServiceMapper;
import com.example.house_moving_service.modules.catalog.mapper.ServiceMapperImpl;
import com.example.house_moving_service.modules.catalog.mapper.ServiceTypeMapper;
import com.example.house_moving_service.modules.catalog.mapper.ServiceTypeMapperImpl;
import com.example.house_moving_service.modules.catalog.repository.ServiceRepository;
import com.example.house_moving_service.modules.catalog.repository.ServiceTypeRepository;
import com.example.house_moving_service.modules.catalog.service.impl.ServiceCatalogServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceCatalogServiceTest {

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private ServiceTypeRepository serviceTypeRepository;

    @Spy
    private ServiceMapper serviceMapper = new ServiceMapperImpl();

    @Spy
    private ServiceTypeMapper serviceTypeMapper = new ServiceTypeMapperImpl(new ServiceMapperImpl());

    @InjectMocks
    private ServiceCatalogServiceImpl serviceCatalogService;

    @Test
    @DisplayName("create: Tạo dịch vụ thành công khi nhóm cha active")
    void testCreate_success() {
        ServiceType parent = ServiceType.builder()
                .id(1)
                .name("Nhóm 1")
                .isActive(true)
                .build();

        CreateServiceRequest req = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ A")
                .description("Mô tả A")
                .unit("lần").basePrice(new BigDecimal("100000.00"))
                .build();

        when(serviceTypeRepository.findById(1)).thenReturn(Optional.of(parent));
        when(serviceRepository.existsByNameAndServiceTypeId("Dịch vụ A", 1)).thenReturn(false);
        when(serviceRepository.save(any(Service.class))).thenAnswer(inv -> {
            Service s = inv.getArgument(0);
            s.setId(10);
            return s;
        });

        ServiceResponse res = serviceCatalogService.create(req);
        assertNotNull(res);
        assertEquals(10, res.getId());
        assertEquals(true, res.getIsActive());
        assertEquals("lần", res.getUnit());
        assertEquals("Dịch vụ A", res.getName());
    }

    @Test
    @DisplayName("create: Ném ERR_SERVICE_TYPE_INACTIVE khi nhóm dịch vụ cha bị vô hiệu hóa")
    void testCreate_parentInactive_throwsException() {
        ServiceType parent = ServiceType.builder()
                .id(1)
                .name("Nhóm 1")
                .isActive(false) // Bị tắt
                .build();

        CreateServiceRequest req = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ A")
                .unit("lần").basePrice(new BigDecimal("100000.00"))
                .build();

        when(serviceTypeRepository.findById(1)).thenReturn(Optional.of(parent));

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.create(req));
        assertEquals(ErrorCode.ERR_SERVICE_TYPE_INACTIVE, ex.getErrorCode());
        verify(serviceRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: Ném ERR_DUPLICATE_NAME khi trùng tên trong cùng nhóm")
    void testCreate_duplicateName_throwsException() {
        ServiceType parent = ServiceType.builder()
                .id(1)
                .name("Nhóm 1")
                .isActive(true)
                .build();

        CreateServiceRequest req = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ A")
                .unit("lần").basePrice(new BigDecimal("100000.00"))
                .build();

        when(serviceTypeRepository.findById(1)).thenReturn(Optional.of(parent));
        when(serviceRepository.existsByNameAndServiceTypeId("Dịch vụ A", 1)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.create(req));
        assertEquals(ErrorCode.ERR_DUPLICATE_NAME, ex.getErrorCode());
    }

    @Test
    @DisplayName("softDelete: Đặt isActive = false, tuyệt đối không gọi deleteById")
    void testSoftDelete_setsInactive() {
        Service existing = Service.builder()
                .id(5)
                .name("Dịch vụ cũ")
                .isActive(true)
                .build();

        when(serviceRepository.findById(5)).thenReturn(Optional.of(existing));

        serviceCatalogService.softDelete(5);

        assertEquals(false, existing.getIsActive());
        verify(serviceRepository).save(existing);
        verify(serviceRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("updateActive: Bật dịch vụ khi nhóm cha đang tắt sẽ ném ERR_SERVICE_TYPE_INACTIVE")
    void testUpdateActive_parentInactive() {
        ServiceType parentInactive = ServiceType.builder()
                .id(1)
                .name("Nhóm tắt")
                .isActive(false)
                .build();

        Service service = Service.builder()
                .id(7)
                .serviceType(parentInactive)
                .isActive(false)
                .build();

        when(serviceRepository.findById(7)).thenReturn(Optional.of(service));

        UpdateServiceActiveRequest req = UpdateServiceActiveRequest.builder()
                .isActive(true)
                .build();

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.updateActive(7, req));
        assertEquals(ErrorCode.ERR_SERVICE_TYPE_INACTIVE, ex.getErrorCode());
    }

    @Test
    @DisplayName("getById: Ném ERR_SERVICE_NOT_FOUND khi ID không tồn tại")
    void testGetById_notFound() {
        when(serviceRepository.findById(999)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.getById(999));
        assertEquals(ErrorCode.ERR_SERVICE_NOT_FOUND, ex.getErrorCode());
        assertEquals("Không tìm thấy dịch vụ với ID: 999", ex.getMessage());
    }

    private Service systemService(ServiceType type) {
        return Service.builder()
                .id(20)
                .serviceType(type)
                .name("Phụ phí khuân vác thang bộ (mỗi lầu)")
                .unit("lần").basePrice(new BigDecimal("50000.00"))
                .isActive(true)
                .code(SystemServiceCode.SURCHARGE_STAIRS)
                .build();
    }

    private ServiceType terrainType() {
        return ServiceType.builder().id(5).name("Địa hình").isActive(true).code(ServiceTypeCode.SURCHARGE).build();
    }

    @Test
    @DisplayName("Chặn 1/3 - updateActive: Tắt dịch vụ hệ thống thì ném ERR_SERVICE_SYSTEM_PROTECTED")
    void testUpdateActive_systemServiceProtected() {
        Service service = systemService(terrainType());
        when(serviceRepository.findById(20)).thenReturn(Optional.of(service));

        UpdateServiceActiveRequest req = UpdateServiceActiveRequest.builder().isActive(false).build();

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.updateActive(20, req));
        assertEquals(ErrorCode.ERR_SERVICE_SYSTEM_PROTECTED, ex.getErrorCode());
        assertEquals(true, service.getIsActive());
        verify(serviceRepository, never()).save(any());
    }

    @Test
    @DisplayName("Chặn 2/3 - softDelete: Xóa dịch vụ hệ thống thì ném ERR_SERVICE_SYSTEM_PROTECTED")
    void testSoftDelete_systemServiceProtected() {
        Service service = systemService(terrainType());
        when(serviceRepository.findById(20)).thenReturn(Optional.of(service));

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.softDelete(20));
        assertEquals(ErrorCode.ERR_SERVICE_SYSTEM_PROTECTED, ex.getErrorCode());
        assertEquals(true, service.getIsActive());
        verify(serviceRepository, never()).save(any());
    }

    @Test
    @DisplayName("update: Sửa giá, tên, mô tả dịch vụ hệ thống thì cho phép, mã vẫn giữ nguyên")
    void testUpdate_systemServicePriceChange_allowed() {
        Service service = systemService(terrainType());
        when(serviceRepository.findById(20)).thenReturn(Optional.of(service));
        when(serviceRepository.save(any(Service.class))).thenAnswer(inv -> inv.getArgument(0));

        when(serviceRepository.existsByNameAndServiceTypeIdAndIdNot("Phụ phí lầu", 5, 20)).thenReturn(false);

        // Client gửi lại đúng mã hiện có (gửi cả object) thì vẫn cho qua
        UpdateServiceRequest req = UpdateServiceRequest.builder()
                .serviceTypeId(5)
                .code(SystemServiceCode.SURCHARGE_STAIRS)
                .name("Phụ phí lầu")
                .description("Mô tả mới")
                .unit("lầu").basePrice(new BigDecimal("60000.00"))
                .build();

        ServiceResponse res = serviceCatalogService.update(20, req);
        assertEquals(new BigDecimal("60000.00"), res.getBasePrice());
        assertEquals("Phụ phí lầu", res.getName());
        assertEquals("Mô tả mới", res.getDescription());
        assertEquals(SystemServiceCode.SURCHARGE_STAIRS, res.getCode());
    }

    @Test
    @DisplayName("update: Chuyển dịch vụ hệ thống sang loại khác mã thì ném ERR_SERVICE_SYSTEM_PROTECTED")
    void testUpdate_systemServiceChangeTypeOtherCode_throws() {
        Service service = systemService(terrainType());
        ServiceType laborType = ServiceType.builder().id(2).name("Nhân công").isActive(true).code(ServiceTypeCode.LABOR).build();
        when(serviceRepository.findById(20)).thenReturn(Optional.of(service));
        when(serviceTypeRepository.findById(2)).thenReturn(Optional.of(laborType));

        UpdateServiceRequest req = UpdateServiceRequest.builder()
                .serviceTypeId(2)
                .name(service.getName())
                .unit("lần").basePrice(new BigDecimal("50000.00"))
                .build();

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.update(20, req));
        assertEquals(ErrorCode.ERR_SERVICE_SYSTEM_PROTECTED, ex.getErrorCode());
        assertEquals(5, service.getServiceType().getId());
    }

    @Test
    @DisplayName("update: Chuyển dịch vụ hệ thống sang loại cùng mã thì cho phép")
    void testUpdate_systemServiceChangeTypeSameCode_allowed() {
        Service service = systemService(terrainType());
        ServiceType otherTerrain = ServiceType.builder().id(9).name("Địa hình 2").isActive(true).code(ServiceTypeCode.SURCHARGE).build();
        when(serviceRepository.findById(20)).thenReturn(Optional.of(service));
        when(serviceTypeRepository.findById(9)).thenReturn(Optional.of(otherTerrain));
        when(serviceRepository.existsByNameAndServiceTypeIdAndIdNot(service.getName(), 9, 20)).thenReturn(false);
        when(serviceRepository.save(any(Service.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateServiceRequest req = UpdateServiceRequest.builder()
                .serviceTypeId(9)
                .name(service.getName())
                .unit("lần").basePrice(new BigDecimal("50000.00"))
                .build();

        ServiceResponse res = serviceCatalogService.update(20, req);
        assertEquals(9, res.getServiceTypeId());
    }

    @Test
    @DisplayName("Chặn 3/3 - update: Đổi mã dịch vụ hệ thống thì ném ERR_SERVICE_CODE_READONLY")
    void testUpdate_changeSystemServiceCode_throws() {
        Service service = systemService(terrainType());
        when(serviceRepository.findById(20)).thenReturn(Optional.of(service));

        UpdateServiceRequest req = UpdateServiceRequest.builder()
                .serviceTypeId(5)
                .code("SURCHARGE_STAIRS_NEW")
                .name(service.getName())
                .unit("lầu").basePrice(new BigDecimal("50000.00"))
                .build();

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.update(20, req));
        assertEquals(ErrorCode.ERR_SERVICE_CODE_READONLY, ex.getErrorCode());
        assertEquals(SystemServiceCode.SURCHARGE_STAIRS, service.getCode());
        verify(serviceRepository, never()).save(any());
    }

    @Test
    @DisplayName("update: Gán mã cho dịch vụ thường thì ném ERR_SERVICE_CODE_READONLY")
    void testUpdate_assignCodeToNormalService_throws() {
        Service normal = Service.builder().id(30).serviceType(terrainType()).name("Dịch vụ thường")
                .unit("lần").basePrice(new BigDecimal("10000.00")).isActive(true).build();
        when(serviceRepository.findById(30)).thenReturn(Optional.of(normal));

        UpdateServiceRequest req = UpdateServiceRequest.builder()
                .serviceTypeId(5)
                .code("WAIT_FEE")
                .name("Dịch vụ thường")
                .unit("lần").basePrice(new BigDecimal("10000.00"))
                .build();

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.update(30, req));
        assertEquals(ErrorCode.ERR_SERVICE_CODE_READONLY, ex.getErrorCode());
        verify(serviceRepository, never()).save(any());
    }

    @Test
    @DisplayName("create: Gửi kèm mã dịch vụ thì ném ERR_SERVICE_CODE_READONLY (dịch vụ hệ thống chỉ thêm bằng migration)")
    void testCreate_withCode_throws() {
        ServiceType parent = ServiceType.builder().id(1).name("Nhóm 1").isActive(true).build();
        when(serviceTypeRepository.findById(1)).thenReturn(Optional.of(parent));

        CreateServiceRequest req = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .code("NEW_SYSTEM_CODE")
                .name("Dịch vụ A")
                .unit("lần").basePrice(new BigDecimal("100000.00"))
                .build();

        AppException ex = assertThrows(AppException.class, () -> serviceCatalogService.create(req));
        assertEquals(ErrorCode.ERR_SERVICE_CODE_READONLY, ex.getErrorCode());
        verify(serviceRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateActive / softDelete: Dịch vụ thường tắt và xóa được")
    void testNormalService_canDeactivateAndDelete() {
        Service normal = Service.builder().id(31).serviceType(terrainType()).name("Dịch vụ thường")
                .unit("lần").basePrice(new BigDecimal("10000.00")).isActive(true).build();
        when(serviceRepository.findById(31)).thenReturn(Optional.of(normal));
        when(serviceRepository.save(any(Service.class))).thenAnswer(inv -> inv.getArgument(0));

        ServiceResponse res = serviceCatalogService.updateActive(31, UpdateServiceActiveRequest.builder().isActive(false).build());
        assertEquals(false, res.getIsActive());

        normal.setIsActive(true);
        serviceCatalogService.softDelete(31);
        assertEquals(false, normal.getIsActive());
    }
}
