package com.example.house_moving_service.modules.identity.mapper;

import com.example.house_moving_service.modules.identity.dto.response.AuthResponse;
import com.example.house_moving_service.modules.identity.dto.response.UserResponse;
import com.example.house_moving_service.modules.identity.entity.User;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class UserMapper {

    /**
     * Chuyển đổi từ Entity User sang DTO UserResponse
     */
    public UserResponse toUserResponse(User user) {
        if (user == null) {
            return null;
        }

        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(getFullName(user))
                .phoneNumber(getPhoneNumber(user))
                .isActive(user.getIsActive())
                .roles(getRoleCodes(user))
                .customerCode(user.getCustomer() != null ? user.getCustomer().getCustomerCode() : null)
                .birthday(user.getCustomer() != null ? user.getCustomer().getBirthday() : null)
                .staffCode(user.getStaff() != null ? user.getStaff().getStaffCode() : null)
                .createdAt(user.getCreatedAt())
                .build();
    }

    /**
     * Chuyển đổi từ Entity User và Token sang DTO AuthResponse
     */
    public AuthResponse toAuthResponse(User user, String accessToken, String refreshToken) {
        if (user == null) {
            return null;
        }

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(getFullName(user))
                .roles(getRoleCodes(user))
                .build();
    }

    /**
     * Họ tên hiển thị: schema v4 lưu ở users.full_name; tài khoản cũ thiếu tên thì lấy từ hồ sơ nhân viên, cuối cùng là email.
     */
    public String getFullName(User user) {
        if (user.getFullName() != null && !user.getFullName().isBlank()) {
            return user.getFullName();
        }
        if (user.getStaff() != null && user.getStaff().getFullName() != null) {
            return user.getStaff().getFullName();
        }
        return user.getEmail();
    }

    /**
     * Số điện thoại: users.phone_number, nhân viên chưa có thì lấy staff.phone_number.
     */
    public String getPhoneNumber(User user) {
        if (user.getPhoneNumber() != null) {
            return user.getPhoneNumber();
        }
        if (user.getStaff() != null) {
            return user.getStaff().getPhoneNumber();
        }
        return null;
    }

    /**
     * Lấy danh sách tên mã vai trò (Role Codes)
     */
    public List<String> getRoleCodes(User user) {
        if (user.getRoles() == null) {
            return List.of();
        }
        return user.getRoles().stream()
                .map(role -> role.getCode().name())
                .toList();
    }
}
