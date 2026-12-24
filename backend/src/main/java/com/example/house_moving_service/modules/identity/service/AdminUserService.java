package com.example.house_moving_service.modules.identity.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.identity.dto.request.CreateUserRequest;
import com.example.house_moving_service.modules.identity.dto.request.StaffProfileRequest;
import com.example.house_moving_service.modules.identity.dto.request.UpdateUserRequest;
import com.example.house_moving_service.modules.identity.dto.request.UserFilterRequest;
import com.example.house_moving_service.modules.identity.dto.response.AdminUserResponse;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import org.springframework.data.domain.Pageable;

/** Admin quản lý tài khoản và hồ sơ nhân viên. */
public interface AdminUserService {

    PageResponse<AdminUserResponse> search(UserFilterRequest filter, Pageable pageable);

    AdminUserResponse getById(Long id);

    /** Tạo tài khoản, kèm hồ sơ khách / nhân viên theo vai trò, và gửi liên kết đặt mật khẩu lần đầu. */
    AdminUserResponse create(CreateUserRequest request, Long actorUserId);

    AdminUserResponse update(Long id, UpdateUserRequest request);

    /**
     * Đổi sang đúng một vai trò. Không tự đổi vai trò của mình; người còn việc dang dở → lỗi 1012. Rời STAFF thì hồ sơ
     * chuyển RESIGNED; vào STAFF thì kích hoạt lại hoặc tạo hồ sơ (kỹ năng mặc định: bốc xếp).
     */
    AdminUserResponse changeRole(Long id, RoleCode role, Long actorUserId);

    /**
     * Khóa / mở khóa. Khóa có hiệu lực ngay, kể cả khi còn việc dang dở (trả ở openWork để Admin chuyển người khác).
     * Không tự khóa mình.
     */
    AdminUserResponse changeActive(Long id, boolean active, Long actorUserId);

    /** Sửa hồ sơ nhân viên của tài khoản STAFF; cho nghỉ việc khi còn việc dang dở → lỗi 1012. */
    AdminUserResponse updateStaffProfile(Long id, StaffProfileRequest request);

    /** Gửi lại liên kết đặt mật khẩu. */
    AdminUserResponse sendPasswordLink(Long id);
}
