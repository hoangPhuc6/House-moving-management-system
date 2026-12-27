package com.example.house_moving_service.modules.pricing.service;

import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.response.PlaceSuggestionResponse;

import java.util.List;

/** Tìm địa chỉ trên bản đồ khi khách đặt đơn. */
public interface PlaceLookupService {

    /** Địa chỉ trong TP.HCM khớp với chữ đang gõ; rỗng khi chữ quá ngắn hoặc không gọi được bản đồ. */
    List<PlaceSuggestionResponse> suggest(String query);

    /** Tọa độ của địa chỉ khách đã chọn; không có thì ném ERR_PLACE_NOT_FOUND. */
    GeoPoint locate(String placeId);
}
