package com.example.house_moving_service.modules.claim.service;

import com.example.house_moving_service.modules.claim.dto.response.ClaimSummary;

import java.time.LocalDateTime;

/** Tra cứu khiếu nại cho module khác (dashboard M11). */
public interface ClaimLookupService {

    /** Số liệu khiếu nại gửi trong [from, to), xem {@link ClaimSummary}. */
    ClaimSummary summarize(LocalDateTime from, LocalDateTime to);
}
