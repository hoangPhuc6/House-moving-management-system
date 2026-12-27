package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.response.PlaceSuggestionResponse;
import com.example.house_moving_service.modules.pricing.helper.GoongPlaceClient;
import com.example.house_moving_service.modules.pricing.helper.GoongPlaceClient.Place;
import com.example.house_moving_service.modules.pricing.service.PlaceLookupService;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PlaceLookupServiceImpl implements PlaceLookupService {

    private static final String CITY = "Hồ Chí Minh";
    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 200;
    private static final int LIMIT = 10;

    private final GoongPlaceClient placeClient;
    private final PricingSettingsProvider pricingSettingsProvider;

    @Override
    public List<PlaceSuggestionResponse> suggest(String query) {
        String text = query == null ? "" : query.trim();
        if (text.length() < MIN_LENGTH || text.length() > MAX_LENGTH) {
            return List.of();
        }
        PricingSettingsSnapshot settings = pricingSettingsProvider.get();
        GeoPoint depot = new GeoPoint(settings.depotLat(), settings.depotLng());
        // Kèm tên thành phố, nếu không Goong trả lẫn nhiều địa chỉ trùng tên đường ở tỉnh khác
        return placeClient.autocomplete(text + ", " + CITY, depot, LIMIT).stream()
                .filter(p -> CITY.equalsIgnoreCase(p.province()) && !p.placeId().isBlank() && !p.commune().isBlank())
                .map(p -> new PlaceSuggestionResponse(p.placeId(), streetOf(p), p.commune()))
                .filter(p -> !p.street().isBlank())
                .toList();
    }

    @Override
    public GeoPoint locate(String placeId) {
        if (placeId == null || placeId.isBlank() || placeId.length() > 500) {
            throw new AppException(ErrorCode.ERR_PLACE_NOT_FOUND);
        }
        return placeClient.locate(placeId).orElseThrow(() -> new AppException(ErrorCode.ERR_PLACE_NOT_FOUND));
    }

    // "35A Nguyễn Thị Út, Đông Hòa, Hồ Chí Minh" → "35A Nguyễn Thị Út"
    private static String streetOf(Place place) {
        String area = ", " + place.commune() + ", " + place.province();
        String text = place.description();
        return text.endsWith(area) ? text.substring(0, text.length() - area.length()) : text;
    }
}
