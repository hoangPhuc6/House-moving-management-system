package com.example.house_moving_service.modules.identity.dto.request;

import com.example.house_moving_service.modules.identity.enums.RoleCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** Admin tạo tài khoản; không nhập mật khẩu, người dùng tự đặt qua liên kết. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateUserRequest {

    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không đúng định dạng")
    @Size(max = 255, message = "Email tối đa 255 ký tự")
    private String email;

    @NotBlank(message = "Họ và tên không được để trống")
    @Size(max = 255, message = "Họ và tên tối đa 255 ký tự")
    private String fullName;

    @Pattern(regexp = "^$|^0\\d{9,10}$", message = "Số điện thoại không hợp lệ")
    private String phoneNumber;

    @NotNull(message = "Chọn vai trò")
    private RoleCode role;

    // Bắt buộc khi vai trò là STAFF
    @Valid
    private StaffProfileRequest staffProfile;

    // Chỉ dùng cho STAFF và COORDINATOR: vào làm giữa tháng thì lương tháng đó tính theo ngày công
    private LocalDate hireDate;
}
