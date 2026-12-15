package com.example.house_moving_service.modules.claim.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Ghi chú khi duyệt (không bắt buộc), từ chối hoặc trả lại (bắt buộc, kiểm ở service). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClaimNoteRequest {

    @Size(max = 5000, message = "Ghi chú tối đa 5000 ký tự")
    private String note;
}
