package com.example.house_moving_service.modules.scheduling.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateResourceDowntimeRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.ResourceDowntimeFilterRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateResourceDowntimeRequest;
import com.example.house_moving_service.modules.scheduling.dto.response.ResourceDowntimeResponse;
import org.springframework.data.domain.Pageable;

/** Lịch nghỉ của xe (bảo dưỡng, sửa chữa, đăng kiểm) và nhân viên (nghỉ phép, ốm). */
public interface ResourceDowntimeService {

    /** Xe / người còn nằm trong chuyến chưa bàn giao trùng khoảng ngày → ERR_DOWNTIME_CONFLICT. */
    ResourceDowntimeResponse create(CreateResourceDowntimeRequest request, Long actorUserId);

    PageResponse<ResourceDowntimeResponse> search(ResourceDowntimeFilterRequest filter, Pageable pageable);

    ResourceDowntimeResponse getById(Integer id);

    ResourceDowntimeResponse update(Integer id, UpdateResourceDowntimeRequest request);

    void delete(Integer id);
}
