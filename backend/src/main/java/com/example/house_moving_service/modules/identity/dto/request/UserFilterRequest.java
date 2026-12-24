package com.example.house_moving_service.modules.identity.dto.request;

import com.example.house_moving_service.modules.identity.enums.RoleCode;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserFilterRequest {

    /** Một phần họ tên, email, số điện thoại hoặc mã nhân viên. */
    private String keyword;

    private RoleCode role;

    private Boolean isActive;
}
