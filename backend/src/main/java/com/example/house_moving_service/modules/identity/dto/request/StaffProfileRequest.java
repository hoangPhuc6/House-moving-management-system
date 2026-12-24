package com.example.house_moving_service.modules.identity.dto.request;

import com.example.house_moving_service.modules.identity.enums.StaffSkill;
import com.example.house_moving_service.modules.identity.enums.StaffWorkStatus;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.Set;

/** Hồ sơ nhân viên vận chuyển. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StaffProfileRequest {

    // Trống = hệ thống cấp mã kế tiếp (hồ sơ mới) hoặc giữ mã cũ (sửa hồ sơ)
    @Pattern(regexp = "^$|^NV-\\d{3,10}$", message = "Mã nhân viên dạng NV-001")
    private String staffCode;

    @NotEmpty(message = "Chọn ít nhất một kỹ năng")
    private Set<StaffSkill> skills;

    // Trống = không có bằng lái
    @Pattern(regexp = "^$|^B2$|^C$", message = "Hạng bằng lái là B2 hoặc C")
    private String licenseClass;

    private LocalDate licenseExpiresAt;

    // Trống = giữ như cũ (hồ sơ mới: ACTIVE)
    private StaffWorkStatus workStatus;

    private LocalDate hireDate;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    private String note;
}
