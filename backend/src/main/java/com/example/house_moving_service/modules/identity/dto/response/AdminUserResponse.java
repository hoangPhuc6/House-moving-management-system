package com.example.house_moving_service.modules.identity.dto.response;

import com.example.house_moving_service.modules.identity.enums.RoleCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/** Tài khoản dưới góc nhìn của Admin. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminUserResponse {

    private Long id;
    private String email;
    private String fullName;
    private String phoneNumber;

    /** Vai trò chính; tài khoản cũ có thể có nhiều vai trò, xem roles. */
    private RoleCode role;
    private List<RoleCode> roles;

    private Boolean isActive;
    private Boolean emailVerified;
    private String customerCode;

    /** Có khi tài khoản từng hoặc đang là nhân viên. */
    private StaffProfileResponse staff;

    private LocalDateTime createdAt;

    /** Chỉ có sau khi khóa: các việc còn dang dở cần chuyển cho người khác. */
    private List<String> openWork;

    /** Chỉ có sau khi tạo / gửi lại mà máy chủ chưa cấu hình gửi thư: Admin tự đưa liên kết cho người dùng. */
    private String setupLink;
}
