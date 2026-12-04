package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.catalog.entity.ServiceType;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import com.example.house_moving_service.modules.catalog.service.ServiceLookupService;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialRequest;
import com.example.house_moving_service.modules.inventory.dto.request.UpdateMaterialRequest;
import com.example.house_moving_service.modules.inventory.dto.request.UpdateMaterialStatusRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.mapper.MaterialMapper;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaterialServiceTest {

    private static final int ITEM_ID = 3;
    private static final int SERVICE_ID = 40;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 16, 9, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

    @Mock
    private InventoryItemRepository itemRepository;
    @Mock
    private ServiceLookupService serviceLookupService;

    private MaterialServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MaterialServiceImpl(itemRepository, new MaterialMapper(), serviceLookupService, CLOCK);
        lenient().when(itemRepository.save(any(InventoryItem.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(itemRepository.saveAndFlush(any(InventoryItem.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static Service service(int id, ServiceTypeCode type, boolean active) {
        return Service.builder().id(id).name("Thùng carton 60x40x40 (vừa)").basePrice(new BigDecimal("25000"))
                .serviceType(ServiceType.builder().id(9).code(type).build()).isActive(active).build();
    }

    private static Service packingService(int id) {
        return service(id, ServiceTypeCode.PACKING, true);
    }

    private void givenService(int id) {
        when(serviceLookupService.findAllByIds(List.of(id))).thenReturn(List.of(packingService(id)));
    }

    private static InventoryItem existingConsumable() {
        return InventoryItem.builder().id(ITEM_ID).name("Thùng carton").kind(InventoryItemKind.CONSUMABLE)
                .unit("thùng").service(packingService(SERVICE_ID)).stock(40).minStock(10).isActive(true).build();
    }

    private static CreateMaterialRequest.CreateMaterialRequestBuilder create(InventoryItemKind kind, Integer serviceId) {
        return CreateMaterialRequest.builder().name(" Thùng carton ").unit(" thùng ").kind(kind).serviceId(serviceId);
    }

    private static void assertCode(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(AppException.class).extracting("errorCode").isEqualTo(code);
    }

    // ---- Tạo ----

    @Test
    @DisplayName("Tạo CONSUMABLE: gắn dịch vụ, tồn = 0, đang hoạt động, minStock mặc định 0, createdAt theo Clock")
    void create_consumable() {
        givenService(SERVICE_ID);
        when(itemRepository.existsByServiceId(SERVICE_ID)).thenReturn(false);

        MaterialResponse res = service.create(create(InventoryItemKind.CONSUMABLE, SERVICE_ID).build());

        ArgumentCaptor<InventoryItem> captor = ArgumentCaptor.forClass(InventoryItem.class);
        verify(itemRepository).saveAndFlush(captor.capture());
        InventoryItem saved = captor.getValue();
        assertThat(saved.getName()).isEqualTo("Thùng carton");
        assertThat(saved.getUnit()).isEqualTo("thùng");
        assertThat(saved.getStock()).isZero();
        assertThat(saved.getMinStock()).isZero();
        assertThat(saved.getIsActive()).isTrue();
        assertThat(saved.getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getService().getId()).isEqualTo(SERVICE_ID);
        assertThat(res.serviceId()).isEqualTo(SERVICE_ID);
        assertThat(res.serviceName()).isEqualTo("Thùng carton 60x40x40 (vừa)");
        assertThat(res.unitPrice()).isEqualByComparingTo("25000");
        assertThat(res.lowStock()).isFalse();
    }

    @Test
    @DisplayName("Tạo TOOL không có dịch vụ: hợp lệ, không gọi catalog")
    void create_tool() {
        MaterialResponse res = service.create(create(InventoryItemKind.TOOL, null).minStock(4).build());

        assertThat(res.serviceId()).isNull();
        assertThat(res.unitPrice()).isNull();
        assertThat(res.minStock()).isEqualTo(4);
        verifyNoInteractions(serviceLookupService);
    }

    @Test
    @DisplayName("CONSUMABLE thiếu serviceId / dịch vụ không tồn tại; TOOL có serviceId → ERR_INVENTORY_SERVICE_INVALID")
    void create_serviceInvalid() {
        assertCode(() -> service.create(create(InventoryItemKind.CONSUMABLE, null).build()),
                ErrorCode.ERR_INVENTORY_SERVICE_INVALID);
        assertCode(() -> service.create(create(InventoryItemKind.TOOL, SERVICE_ID).build()),
                ErrorCode.ERR_INVENTORY_SERVICE_INVALID);
        when(serviceLookupService.findAllByIds(List.of(999))).thenReturn(List.of());
        assertCode(() -> service.create(create(InventoryItemKind.CONSUMABLE, 999).build()),
                ErrorCode.ERR_INVENTORY_SERVICE_INVALID);
        verify(itemRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Dịch vụ đã gắn với hàng khác → ERR_INVENTORY_SERVICE_DUPLICATE, không lưu")
    void create_serviceDuplicate() {
        givenService(SERVICE_ID);
        when(itemRepository.existsByServiceId(SERVICE_ID)).thenReturn(true);

        assertCode(() -> service.create(create(InventoryItemKind.CONSUMABLE, SERVICE_ID).build()),
                ErrorCode.ERR_INVENTORY_SERVICE_DUPLICATE);
        verify(itemRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Hai Admin gắn cùng dịch vụ một lúc: DB chặn UNIQUE service_id → ERR_INVENTORY_SERVICE_DUPLICATE")
    void create_concurrentUniqueViolation() {
        givenService(SERVICE_ID);
        when(itemRepository.existsByServiceId(SERVICE_ID)).thenReturn(false);
        when(itemRepository.saveAndFlush(any(InventoryItem.class))).thenThrow(new DataIntegrityViolationException(
                "insert", new RuntimeException("duplicate key value violates unique constraint "
                + "\"inventory_items_service_id_key\"  Detail: Key (service_id)=(40) already exists.")));

        assertCode(() -> service.create(create(InventoryItemKind.CONSUMABLE, SERVICE_ID).build()),
                ErrorCode.ERR_INVENTORY_SERVICE_DUPLICATE);
    }

    @Test
    @DisplayName("Lỗi ràng buộc khác (không phải service_id) giữ nguyên, không đổi thành 9013")
    void create_otherIntegrityViolation() {
        givenService(SERVICE_ID);
        when(itemRepository.existsByServiceId(SERVICE_ID)).thenReturn(false);
        when(itemRepository.saveAndFlush(any(InventoryItem.class))).thenThrow(new DataIntegrityViolationException(
                "insert", new RuntimeException("null value in column \"name\"")));

        assertThatThrownBy(() -> service.create(create(InventoryItemKind.CONSUMABLE, SERVICE_ID).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Dịch vụ đang tắt hoặc không thuộc loại PACKING → ERR_INVENTORY_SERVICE_INVALID, không lưu")
    void create_serviceInactiveOrNotPacking() {
        when(serviceLookupService.findAllByIds(List.of(50)))
                .thenReturn(List.of(service(50, ServiceTypeCode.PACKING, false)));
        assertCode(() -> service.create(create(InventoryItemKind.CONSUMABLE, 50).build()),
                ErrorCode.ERR_INVENTORY_SERVICE_INVALID);

        when(serviceLookupService.findAllByIds(List.of(51)))
                .thenReturn(List.of(service(51, ServiceTypeCode.ASSEMBLY, true)));
        assertCode(() -> service.create(create(InventoryItemKind.CONSUMABLE, 51).build()),
                ErrorCode.ERR_INVENTORY_SERVICE_INVALID);

        verify(itemRepository, never()).existsByServiceId(any());
        verify(itemRepository, never()).saveAndFlush(any());
    }

    // ---- Sửa ----

    @Test
    @DisplayName("Sửa giữ nguyên dịch vụ (dù dịch vụ đã bị tắt): không kiểm lại, sửa được tên / minStock")
    void update_keepSameService_noRecheck() {
        InventoryItem item = existingConsumable();
        item.setService(service(SERVICE_ID, ServiceTypeCode.PACKING, false));
        when(itemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));

        MaterialResponse res = service.update(ITEM_ID, UpdateMaterialRequest.builder()
                .name("Thùng mới").unit("thùng").minStock(7).serviceId(SERVICE_ID).build());

        assertThat(res.name()).isEqualTo("Thùng mới");
        assertThat(res.serviceId()).isEqualTo(SERVICE_ID);
        verifyNoInteractions(serviceLookupService);
        verify(itemRepository, never()).existsByServiceIdAndIdNot(any(), any());
    }

    @Test
    @DisplayName("Sửa đổi sang dịch vụ không phải PACKING → ERR_INVENTORY_SERVICE_INVALID")
    void update_changeToNonPacking() {
        when(itemRepository.findById(ITEM_ID)).thenReturn(Optional.of(existingConsumable()));
        when(serviceLookupService.findAllByIds(List.of(51)))
                .thenReturn(List.of(service(51, ServiceTypeCode.LABOR, true)));

        assertCode(() -> service.update(ITEM_ID, UpdateMaterialRequest.builder()
                .name("a").unit("b").minStock(0).serviceId(51).build()), ErrorCode.ERR_INVENTORY_SERVICE_INVALID);
        verify(itemRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Sửa: đổi name / unit / minStock / serviceId, không đổi kind / stock; giữ dịch vụ của chính mình hợp lệ")
    void update_success() {
        when(itemRepository.findById(ITEM_ID)).thenReturn(Optional.of(existingConsumable()));
        givenService(41);
        when(itemRepository.existsByServiceIdAndIdNot(41, ITEM_ID)).thenReturn(false);

        MaterialResponse res = service.update(ITEM_ID, UpdateMaterialRequest.builder()
                .name(" Thùng to ").unit(" cái ").minStock(5).serviceId(41).build());

        assertThat(res.name()).isEqualTo("Thùng to");
        assertThat(res.unit()).isEqualTo("cái");
        assertThat(res.minStock()).isEqualTo(5);
        assertThat(res.serviceId()).isEqualTo(41);
        assertThat(res.kind()).isEqualTo(InventoryItemKind.CONSUMABLE);
        assertThat(res.stock()).isEqualTo(40);
    }

    @Test
    @DisplayName("Sửa: bỏ dịch vụ của CONSUMABLE → INVALID; dịch vụ thuộc hàng khác → DUPLICATE")
    void update_serviceRules() {
        when(itemRepository.findById(ITEM_ID)).thenReturn(Optional.of(existingConsumable()));
        assertCode(() -> service.update(ITEM_ID, UpdateMaterialRequest.builder()
                .name("a").unit("b").minStock(0).serviceId(null).build()), ErrorCode.ERR_INVENTORY_SERVICE_INVALID);

        givenService(41);
        when(itemRepository.existsByServiceIdAndIdNot(41, ITEM_ID)).thenReturn(true);
        assertCode(() -> service.update(ITEM_ID, UpdateMaterialRequest.builder()
                .name("a").unit("b").minStock(0).serviceId(41).build()), ErrorCode.ERR_INVENTORY_SERVICE_DUPLICATE);
        verify(itemRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Sửa / xem hàng không tồn tại → ERR_MATERIAL_NOT_FOUND")
    void notFound() {
        when(itemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());

        assertCode(() -> service.getById(ITEM_ID), ErrorCode.ERR_MATERIAL_NOT_FOUND);
        assertCode(() -> service.update(ITEM_ID, UpdateMaterialRequest.builder()
                .name("a").unit("b").minStock(0).build()), ErrorCode.ERR_MATERIAL_NOT_FOUND);
    }

    // ---- Bật / tắt ----

    @Test
    @DisplayName("Tắt hàng: lưu isActive = false; trạng thái không đổi thì không lưu")
    void updateStatus() {
        when(itemRepository.findById(ITEM_ID)).thenReturn(Optional.of(existingConsumable()));

        assertThat(service.updateStatus(ITEM_ID, new UpdateMaterialStatusRequest(false)).isActive()).isFalse();
        verify(itemRepository).save(any());

        when(itemRepository.findById(4)).thenReturn(Optional.of(InventoryItem.builder().id(4).name("x")
                .kind(InventoryItemKind.TOOL).isActive(true).build()));
        service.updateStatus(4, new UpdateMaterialStatusRequest(true));
        verify(itemRepository, org.mockito.Mockito.times(1)).save(any());
    }
}
