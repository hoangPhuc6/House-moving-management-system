package com.example.house_moving_service.modules.identity.controller.admin;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.identity.dto.request.ChangeUserActiveRequest;
import com.example.house_moving_service.modules.identity.dto.request.ChangeUserRoleRequest;
import com.example.house_moving_service.modules.identity.dto.request.CreateUserRequest;
import com.example.house_moving_service.modules.identity.dto.request.StaffProfileRequest;
import com.example.house_moving_service.modules.identity.dto.request.UpdateUserRequest;
import com.example.house_moving_service.modules.identity.dto.request.UserFilterRequest;
import com.example.house_moving_service.modules.identity.dto.response.AdminUserResponse;
import com.example.house_moving_service.modules.identity.service.AdminUserService;
import com.example.house_moving_service.security.access.AdminOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
@AdminOnly
@RequiredArgsConstructor
@Tag(name = "Admin - Users", description = "Quản lý tài khoản, vai trò và hồ sơ nhân viên dành cho Quản trị viên")
@SecurityRequirement(name = "bearerAuth")
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping
    @Operation(summary = "Danh sách tài khoản",
            description = "Lọc không bắt buộc: keyword (họ tên, email, số điện thoại, mã nhân viên), role, isActive.")
    public ResponseEntity<ApiResponse<PageResponse<AdminUserResponse>>> search(
            @ParameterObject UserFilterRequest filter,
            @ParameterObject @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.ok(adminUserService.search(filter, pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết một tài khoản")
    public ResponseEntity<ApiResponse<AdminUserResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(adminUserService.getById(id)));
    }

    @PostMapping
    @Operation(summary = "Tạo tài khoản",
            description = "Không nhập mật khẩu: người dùng nhận email có liên kết đặt mật khẩu lần đầu. Máy chủ chưa cấu hình "
                    + "gửi thư thì liên kết trả ở setupLink. Vai trò STAFF phải kèm staffProfile. Trùng email → 409 (1004), "
                    + "trùng mã nhân viên → 409 (1011).")
    public ResponseEntity<ApiResponse<AdminUserResponse>> create(
            @Valid @RequestBody CreateUserRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Tạo tài khoản thành công",
                adminUserService.create(request, userDetails.getId())));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Sửa họ tên, số điện thoại")
    public ResponseEntity<ApiResponse<AdminUserResponse>> update(
            @PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cập nhật tài khoản thành công", adminUserService.update(id, request)));
    }

    @PatchMapping("/{id}/role")
    @Operation(summary = "Đổi vai trò",
            description = "Không tự đổi vai trò của mình (1010). Còn chuyến, khảo sát hoặc đơn chưa xong → 409 (1012). Rời vai "
                    + "trò STAFF thì hồ sơ chuyển nghỉ việc; người dùng phải đăng nhập lại.")
    public ResponseEntity<ApiResponse<AdminUserResponse>> changeRole(
            @PathVariable Long id, @Valid @RequestBody ChangeUserRoleRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đổi vai trò thành công",
                adminUserService.changeRole(id, request.getRole(), userDetails.getId())));
    }

    @PatchMapping("/{id}/active")
    @Operation(summary = "Khóa / mở khóa tài khoản",
            description = "Khóa có hiệu lực ngay, phiên đang đăng nhập bị từ chối. openWork liệt kê việc còn dang dở cần chuyển "
                    + "người khác. Không tự khóa mình (1010).")
    public ResponseEntity<ApiResponse<AdminUserResponse>> changeActive(
            @PathVariable Long id, @Valid @RequestBody ChangeUserActiveRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success(request.getIsActive() ? "Đã mở khóa tài khoản" : "Đã khóa tài khoản",
                adminUserService.changeActive(id, request.getIsActive(), userDetails.getId())));
    }

    @PutMapping("/{id}/staff-profile")
    @Operation(summary = "Sửa hồ sơ nhân viên",
            description = "Chỉ tài khoản STAFF. Có kỹ năng DRIVE thì bắt buộc hạng (B2 / C) và hạn bằng lái. Cho nghỉ việc hoặc bỏ "
                    + "kỹ năng lái khi còn chuyến / khảo sát chưa xong → 409 (1012).")
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateStaffProfile(
            @PathVariable Long id, @Valid @RequestBody StaffProfileRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cập nhật hồ sơ nhân viên thành công",
                adminUserService.updateStaffProfile(id, request)));
    }

    @PostMapping("/{id}/password-link")
    @Operation(summary = "Gửi lại liên kết đặt mật khẩu", description = "Liên kết cũ hết hiệu lực. setupLink như API tạo tài khoản.")
    public ResponseEntity<ApiResponse<AdminUserResponse>> sendPasswordLink(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Đã cấp liên kết đặt mật khẩu", adminUserService.sendPasswordLink(id)));
    }
}
