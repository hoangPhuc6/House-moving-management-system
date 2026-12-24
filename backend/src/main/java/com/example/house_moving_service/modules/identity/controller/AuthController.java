package com.example.house_moving_service.modules.identity.controller;

import com.example.house_moving_service.modules.identity.dto.request.LoginRequest;
import com.example.house_moving_service.modules.identity.dto.request.RefreshTokenRequest;
import com.example.house_moving_service.modules.identity.dto.request.RegisterRequest;
import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.identity.dto.response.AuthResponse;
import com.example.house_moving_service.modules.identity.dto.response.TokenRefreshResponse;
import com.example.house_moving_service.modules.identity.dto.response.UserResponse;
import com.example.house_moving_service.modules.identity.dto.request.ForgotPasswordRequest;
import com.example.house_moving_service.modules.identity.dto.request.ResetPasswordRequest;
import com.example.house_moving_service.modules.identity.service.AuthService;
import com.example.house_moving_service.modules.identity.service.PasswordResetService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserResponse>> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Đăng ký tài khoản thành công", response));
    }


    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", response));
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<ApiResponse<TokenRefreshResponse>> refreshToken(@Valid @RequestBody RefreshTokenRequest req) {
        TokenRefreshResponse response = authService.refreshToken(req.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success("Cấp lại Access Token thành công", response));
    }

    // Luôn trả cùng một câu, không cho biết email có tài khoản hay không
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.requestReset(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success(
                "Nếu email đã đăng ký, liên kết đặt lại mật khẩu sẽ được gửi tới hộp thư trong ít phút"));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.success("Đặt mật khẩu mới thành công, vui lòng đăng nhập"));
    }
}
