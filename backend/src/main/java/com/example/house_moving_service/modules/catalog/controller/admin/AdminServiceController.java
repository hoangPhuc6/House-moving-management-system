package com.example.house_moving_service.modules.catalog.controller.admin;

import com.example.house_moving_service.modules.catalog.dto.request.CreateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceActiveRequest;
import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.catalog.dto.response.ServiceResponse;
import com.example.house_moving_service.modules.catalog.service.ServiceCatalogService;
import com.example.house_moving_service.security.access.AdminOnly;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/services")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Services", description = "APIs quản lý dịch vụ và giá niêm yết dành cho Quản trị viên")
public class AdminServiceController {

    private final ServiceCatalogService serviceCatalogService;

    @PostMapping
    @Operation(summary = "Tạo mới dịch vụ kèm base_price")
    public ResponseEntity<ApiResponse<ServiceResponse>> create(
            @Valid @RequestBody CreateServiceRequest request) {
        ServiceResponse response = serviceCatalogService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tạo dịch vụ thành công", response));
    }

    @GetMapping
    @Operation(summary = "Quản lý danh sách dịch vụ (hỗ trợ lọc theo typeId và isActive)")
    public ResponseEntity<ApiResponse<List<ServiceResponse>>> getAll(
            @RequestParam(required = false) Integer typeId,
            @RequestParam(required = false) Boolean isActive) {
        List<ServiceResponse> response = serviceCatalogService.getAll(typeId, isActive);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết một dịch vụ theo ID")
    public ResponseEntity<ApiResponse<ServiceResponse>> getById(@PathVariable Integer id) {
        ServiceResponse response = serviceCatalogService.getById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cập nhật thông tin dịch vụ (tên, mô tả, đơn vị, base_price, nhóm dịch vụ)")
    public ResponseEntity<ApiResponse<ServiceResponse>> update(
            @PathVariable Integer id,
            @Valid @RequestBody UpdateServiceRequest request) {
        ServiceResponse response = serviceCatalogService.update(id, request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật dịch vụ thành công", response));
    }

    @PatchMapping("/{id}/active")
    @Operation(summary = "Bật / tắt dịch vụ (body: isActive). Dịch vụ hệ thống không tắt được")
    public ResponseEntity<ApiResponse<ServiceResponse>> updateActive(
            @PathVariable Integer id,
            @Valid @RequestBody UpdateServiceActiveRequest request) {
        ServiceResponse response = serviceCatalogService.updateActive(id, request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật trạng thái dịch vụ thành công", response));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa mềm dịch vụ (chuyển sang ngừng hoạt động). Dịch vụ hệ thống không xóa được")
    public ResponseEntity<ApiResponse<Void>> softDelete(@PathVariable Integer id) {
        serviceCatalogService.softDelete(id);
        return ResponseEntity.ok(ApiResponse.success("Xóa dịch vụ thành công (đã chuyển sang ngừng hoạt động)"));
    }
}

