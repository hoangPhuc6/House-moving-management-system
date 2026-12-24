package com.example.house_moving_service.modules.identity.service;

import com.example.house_moving_service.modules.identity.dto.response.StaffRosterEntry;
import com.example.house_moving_service.modules.identity.entity.Staff;

import java.util.List;
import java.util.Optional;

/** Danh sách mọi hồ sơ nhân viên (kể cả đã nghỉ việc), dành cho module tính lương. */
public interface StaffRosterService {

    /** Sắp theo mã nhân viên. */
    List<StaffRosterEntry> findAll();

    Optional<StaffRosterEntry> findById(Long staffId);

    /** Reference (proxy) tới hồ sơ nhân viên theo staff.id để gắn quan hệ JPA. */
    Staff getReference(Long staffId);
}
