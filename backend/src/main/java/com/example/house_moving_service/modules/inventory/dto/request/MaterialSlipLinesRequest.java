package com.example.house_moving_service.modules.inventory.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Dòng hàng cho sửa phiếu (quantity = số issued mới, món không có trong danh sách bị bỏ khỏi phiếu) và xuất thêm
 * (quantity = số cộng thêm). Không được trùng inventoryItemId, quantity &gt; 0.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaterialSlipLinesRequest {

    @NotEmpty(message = "Danh sách dòng không được để trống")
    private List<@Valid MaterialSlipLineRequest> lines;

    @Size(max = 5000, message = "Ghi chú tối đa 5000 ký tự")
    private String note;
}
