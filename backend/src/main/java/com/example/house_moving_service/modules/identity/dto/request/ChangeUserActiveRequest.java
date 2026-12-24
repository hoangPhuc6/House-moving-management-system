package com.example.house_moving_service.modules.identity.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ChangeUserActiveRequest {

    /** false = khóa, true = mở khóa. */
    @NotNull(message = "Thiếu trạng thái tài khoản")
    private Boolean isActive;
}
