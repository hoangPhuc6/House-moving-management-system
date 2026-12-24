package com.example.house_moving_service.modules.identity.service;

import java.util.List;

/**
 * Điểm mở rộng để phần tài khoản hỏi "người này còn việc dang dở không" trước khi đổi vai trò / cho nghỉ việc, mà không
 * phụ thuộc ngược vào các module nghiệp vụ. Mỗi module có việc giao cho người dùng thì cài đặt một bản.
 */
public interface AccountWorkloadGateway {

    /** Mô tả ngắn từng việc chưa xong của tài khoản (users.id), ví dụ "chuyến của đơn BK-2026-0001"; không có thì rỗng. */
    List<String> findOpenWork(Long userId);
}
