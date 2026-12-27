package com.example.house_moving_service.modules.identity.controller;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.identity.dto.request.ChangePasswordRequest;
import com.example.house_moving_service.modules.identity.dto.request.UpdateProfileRequest;
import com.example.house_moving_service.modules.identity.dto.response.AuthResponse;
import com.example.house_moving_service.modules.identity.dto.response.UserResponse;
import com.example.house_moving_service.modules.identity.service.AuthService;
import com.example.house_moving_service.modules.identity.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final AuthService authService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> getCurrentUser(Authentication authentication) {
        UserResponse response = userService.getCurrentUser(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Lấy thông tin người dùng thành công", response));
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> updateCurrentUser(Authentication authentication,
                                                                       @Valid @RequestBody UpdateProfileRequest request) {
        UserResponse response = userService.updateCurrentUser(authentication.getName(), request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật hồ sơ thành công", response));
    }

    @PostMapping("/me/password")
    public ResponseEntity<ApiResponse<AuthResponse>> changePassword(Authentication authentication,
                                                                    @Valid @RequestBody ChangePasswordRequest request) {
        AuthResponse response = authService.changePassword(authentication.getName(), request);
        return ResponseEntity.ok(ApiResponse.success("Đã đổi mật khẩu", response));
    }
}
