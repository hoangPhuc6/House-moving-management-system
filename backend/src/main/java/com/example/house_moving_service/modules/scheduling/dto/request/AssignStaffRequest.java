package com.example.house_moving_service.modules.scheduling.dto.request;

import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Danh sách nhân viên của chuyến (ghi đè): người không có trong danh sách bị hủy phân công.
 * DRIVER phải kèm vehicleId là một xe đang có trên chuyến (mỗi xe đúng 1 tài xế); LOADER không có vehicleId.
 * Tối đa 1 dòng leader = true; không đánh dấu ai thì Leader mặc định là tài xế xe lớn nhất. Kiểm tra chéo ở service.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssignStaffRequest {

    @NotEmpty(message = "Phải chọn ít nhất 1 nhân viên")
    @Size(max = 50, message = "Một chuyến tối đa 50 nhân viên")
    private List<@Valid @NotNull(message = "Dòng phân công không được để trống") Item> assignments;

    @Getter
    @Setter
    @NoArgsConstructor
    // private: chỉ cho @Builder. Để public thì Jackson tạo object bằng constructor này, trường bị thiếu mất giá trị mặc định
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    @Builder
    public static class Item {

        // users.id của nhân viên (tài khoản role STAFF)
        @NotNull(message = "ID tài khoản nhân viên không được để trống")
        private Long userId;

        @NotNull(message = "Vai trò không được để trống (DRIVER / LOADER)")
        private StaffAssignmentRole role;

        // Xe người này lái, bắt buộc khi role = DRIVER
        private Integer vehicleId;

        private boolean leader;
    }
}
