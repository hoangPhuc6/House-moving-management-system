package com.example.house_moving_service.modules.identity.dto.request;

import com.example.house_moving_service.modules.identity.enums.RoleCode;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ChangeUserRoleRequest {

    @NotNull(message = "Chọn vai trò")
    private RoleCode role;
}
