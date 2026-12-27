package com.example.house_moving_service.modules.pricing.controller;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.modules.pricing.dto.GeoPoint;
import com.example.house_moving_service.modules.pricing.dto.response.PlaceSuggestionResponse;
import com.example.house_moving_service.modules.pricing.service.PlaceLookupService;
import com.example.house_moving_service.security.access.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Gọi bản đồ qua backend để API key không lộ ra trình duyệt. Bắt đăng nhập vì mỗi lượt gọi Goong đều tính tiền. */
@RestController
@RequestMapping("/api/v1/places")
@RequiredArgsConstructor
@AuthenticatedUser
@Tag(name = "Places", description = "Gợi ý địa chỉ và tọa độ khi đặt đơn")
@SecurityRequirement(name = "bearerAuth")
public class PlaceController {

    private final PlaceLookupService placeLookupService;

    @GetMapping("/suggestions")
    @Operation(summary = "Gợi ý địa chỉ", description = "Địa chỉ trong TP.HCM khớp với chữ đang gõ (từ 3 ký tự). Chưa có khóa Goong hoặc Goong lỗi thì trả danh sách rỗng.")
    public ResponseEntity<ApiResponse<List<PlaceSuggestionResponse>>> suggest(@RequestParam("q") String query) {
        return ResponseEntity.ok(ApiResponse.success(placeLookupService.suggest(query)));
    }

    @GetMapping("/location")
    @Operation(summary = "Tọa độ của một gợi ý", description = "Nhận placeId từ API gợi ý. Không tìm được tọa độ thì trả 404 mã 3030.")
    public ResponseEntity<ApiResponse<GeoPoint>> locate(@RequestParam String placeId) {
        return ResponseEntity.ok(ApiResponse.success(placeLookupService.locate(placeId)));
    }
}
