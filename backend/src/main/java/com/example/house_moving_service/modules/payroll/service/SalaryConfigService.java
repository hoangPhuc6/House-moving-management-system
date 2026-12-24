package com.example.house_moving_service.modules.payroll.service;

import com.example.house_moving_service.modules.payroll.dto.request.SaveSalaryConfigRequest;
import com.example.house_moving_service.modules.payroll.dto.response.SalaryConfigResponse;
import com.example.house_moving_service.modules.payroll.dto.response.StaffSalaryResponse;

import java.util.List;

/** Mức lương từng nhân viên, phía Admin. */
public interface SalaryConfigService {

    /** Nhân viên đang làm, và người đã nghỉ còn mức lương. */
    List<StaffSalaryResponse> findAll();

    /** Thêm mức mới, hoặc ghi đè mức cùng tháng; các bảng lương nháp từ tháng đó được tính lại theo mức mới. */
    SalaryConfigResponse save(Long staffId, SaveSalaryConfigRequest request, Long actorUserId);
}
