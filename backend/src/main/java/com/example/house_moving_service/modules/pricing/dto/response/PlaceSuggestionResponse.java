package com.example.house_moving_service.modules.pricing.dto.response;

/**
 * Một dòng gợi ý khi khách gõ địa chỉ.
 *
 * @param placeId mã để hỏi tọa độ khi khách chọn dòng này
 * @param street  số nhà, tên đường (kèm tên địa điểm nếu có), không gồm phường và tỉnh
 * @param commune tên phường / xã mới, không có chữ "Phường" / "Xã" ở đầu
 */
public record PlaceSuggestionResponse(String placeId, String street, String commune) {
}
