package com.example.house_moving_service.modules.claim.dto.request;

import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/** Bộ lọc khiếu nại (query param), mọi field không bắt buộc; from / to lọc theo ngày gửi, keyword theo mã đơn. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClaimFilterRequest {

    private ClaimStatus status;

    private Integer bookingId;

    private String keyword;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;
}
