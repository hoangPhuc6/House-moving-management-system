package com.example.house_moving_service.modules.pricing.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.dto.PricingSettingsSnapshot;
import com.example.house_moving_service.modules.pricing.dto.response.PlaceSuggestionResponse;
import com.example.house_moving_service.modules.pricing.helper.GoongPlaceClient;
import com.example.house_moving_service.modules.pricing.helper.GoongPlaceClient.Place;
import com.example.house_moving_service.modules.pricing.service.PricingSettingsProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlaceLookupServiceTest {

    @Mock
    private GoongPlaceClient placeClient;
    @Mock
    private PricingSettingsProvider pricingSettingsProvider;
    @InjectMocks
    private PlaceLookupServiceImpl service;

    @Test
    @DisplayName("Chỉ giữ địa chỉ trong TP.HCM, bỏ phần phường và tỉnh khỏi số nhà, tên đường")
    void suggest() {
        PricingSettingsSnapshot settings = mock(PricingSettingsSnapshot.class);
        when(settings.depotLat()).thenReturn(new BigDecimal("10.8016"));
        when(settings.depotLng()).thenReturn(new BigDecimal("106.6527"));
        when(pricingSettingsProvider.get()).thenReturn(settings);
        when(placeClient.autocomplete(eq("128 Ung Văn Khiêm, Hồ Chí Minh"), any(), anyInt())).thenReturn(List.of(
                new Place("a", "128 Ung Văn Khiêm, Thạnh Mỹ Tây, Hồ Chí Minh", "Thạnh Mỹ Tây", "Hồ Chí Minh"),
                new Place("b", "128 Ung Văn Khiêm, Cái Khế, Cần Thơ", "Cái Khế", "Cần Thơ"),
                new Place("c", "Hồ Chí Minh", "", "Hồ Chí Minh")));

        assertThat(service.suggest(" 128 Ung Văn Khiêm "))
                .containsExactly(new PlaceSuggestionResponse("a", "128 Ung Văn Khiêm", "Thạnh Mỹ Tây"));
    }

    @Test
    @DisplayName("Chữ gõ dưới 3 ký tự: trả rỗng, không gọi bản đồ")
    void tooShort() {
        assertThat(service.suggest(" 12 ")).isEmpty();
        assertThat(service.suggest(null)).isEmpty();
        verifyNoInteractions(placeClient);
    }

    @Test
    @DisplayName("Không có tọa độ: báo ERR_PLACE_NOT_FOUND")
    void locateMissing() {
        when(placeClient.locate("x")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.locate("x")).isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.ERR_PLACE_NOT_FOUND);
    }
}
