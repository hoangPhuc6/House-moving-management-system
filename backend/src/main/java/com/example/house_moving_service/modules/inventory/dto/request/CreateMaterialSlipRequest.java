package com.example.house_moving_service.modules.inventory.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Lập phiếu vật tư. Không gửi lines (hoặc rỗng) thì lấy các dòng vật tư (MATERIAL) trên báo giá ACCEPTED, khớp hàng kho
 * theo service_id, số lượng làm tròn lên. Gửi lines thì dùng đúng các dòng này (Admin sửa số lượng, thêm dụng cụ).
 * Không được trùng inventoryItemId.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateMaterialSlipRequest {

    private List<@Valid MaterialSlipLineRequest> lines;

    @Size(max = 5000, message = "Ghi chú tối đa 5000 ký tự")
    private String note;
}
