package com.example.house_moving_service.modules.inventory.controller.management;

import com.example.house_moving_service.common.dto.ApiResponse;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.inventory.dto.request.ConfirmMaterialSlipReturnRequest;
import com.example.house_moving_service.modules.inventory.dto.request.CreateMaterialSlipRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipLinesRequest;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipSuggestionResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialSlipSummaryResponse;
import com.example.house_moving_service.modules.inventory.dto.response.PendingSlipBookingResponse;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipService;
import com.example.house_moving_service.security.access.AdminOnly;
import com.example.house_moving_service.security.access.StaffOnly;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/management")
@StaffOnly
@RequiredArgsConstructor
@Tag(name = "Management - Material slips", description = "Lập phiếu vật tư theo báo giá, tra cứu phiếu, kiểm nhận hàng Leader trả. "
        + "Xem: ADMIN và COORDINATOR; lập phiếu, sửa dòng, xuất thêm, kiểm nhận: chỉ ADMIN (403)")
@SecurityRequirement(name = "bearerAuth")
public class ManagementMaterialSlipController {

    private final MaterialSlipService materialSlipService;

    @AdminOnly
    @PostMapping("/bookings/{bookingId}/material-slip")
    @Operation(
            summary = "Lập phiếu vật tư (→ PREPARED)",
            description = "Đơn phải là FULL_PACKAGE, đang QUOTED_PENDING_SCHEDULE hoặc ASSIGNED, có báo giá ACCEPTED và "
                    + "chưa có phiếu (409 mã 9015). Không gửi lines thì lấy các dòng vật tư trên báo giá, khớp hàng kho "
                    + "theo dịch vụ, số lượng làm tròn lên; gửi lines thì dùng đúng các dòng đó (thêm dụng cụ, sửa số). "
                    + "Mỗi dòng ghi issued và trừ tồn ngay bằng giao dịch OUT gắn phiếu. Một món thiếu tồn (409 mã 9004) "
                    + "hoặc đang tắt thì không ghi gì."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> create(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId,
            @Valid @RequestBody(required = false) CreateMaterialSlipRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        MaterialSlipResponse response = materialSlipService.create(bookingId, request, userDetails.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Đã lập phiếu vật tư", response));
    }

    @GetMapping("/bookings/{bookingId}/material-slip/suggestion")
    @Operation(
            summary = "Gợi ý dòng phiếu từ báo giá",
            description = "Lấy các dòng vật tư trên báo giá ACCEPTED, khớp hàng kho theo dịch vụ, số lượng làm tròn lên, "
                    + "kèm tồn hiện tại. Dòng không khớp được hàng kho nằm trong unmatched. Không ghi gì. Dụng cụ không "
                    + "có trên báo giá, Admin tự thêm khi lập phiếu."
    )
    public ResponseEntity<ApiResponse<MaterialSlipSuggestionResponse>> suggest(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId) {
        return ResponseEntity.ok(ApiResponse.ok(materialSlipService.suggest(bookingId)));
    }

    @GetMapping("/bookings/{bookingId}/material-slip")
    @Operation(
            summary = "Xem phiếu vật tư của đơn",
            description = "Kèm các dòng và tồn hiện tại của từng món. Đơn chưa có phiếu thì 404 mã 9014."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> getByBooking(
            @Parameter(description = "ID đơn hàng", required = true) @PathVariable Integer bookingId) {
        return ResponseEntity.ok(ApiResponse.ok(materialSlipService.getByBooking(bookingId)));
    }

    @GetMapping("/material-slips/pending-bookings")
    @Operation(
            summary = "Đơn chờ lập phiếu vật tư",
            description = "Đơn FULL_PACKAGE ở QUOTED_PENDING_SCHEDULE hoặc ASSIGNED (đã cọc theo báo giá ACCEPTED) mà "
                    + "chưa có phiếu. Không truyền sort thì ngày chuyển gần nhất trước."
    )
    public ResponseEntity<ApiResponse<PageResponse<PendingSlipBookingResponse>>> findPendingBookings(
            @ParameterObject @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.ok(materialSlipService.findPendingBookings(pageable)));
    }

    @GetMapping("/material-slips")
    @Operation(
            summary = "Danh sách phiếu vật tư (phân trang)",
            description = "Lọc status, bookingId. Không truyền sort thì mới nhất trước."
    )
    public ResponseEntity<ApiResponse<PageResponse<MaterialSlipSummaryResponse>>> search(
            @ParameterObject MaterialSlipFilterRequest filter,
            @ParameterObject @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.ok(materialSlipService.search(filter, pageable)));
    }

    @GetMapping("/material-slips/{id}")
    @Operation(
            summary = "Chi tiết phiếu vật tư",
            description = "Kèm các dòng (issued, returned, shortfall = issued − returned) và tồn hiện tại của từng món."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> getById(
            @Parameter(description = "ID phiếu vật tư", required = true) @PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.ok(materialSlipService.getById(id)));
    }

    @AdminOnly
    @PutMapping("/material-slips/{id}/lines")
    @Operation(
            summary = "Sửa dòng phiếu (chỉ khi PREPARED)",
            description = "Thay toàn bộ danh sách dòng, quantity là số issued mới. Tăng thì OUT phần chênh, giảm thì "
                    + "RETURN phần chênh, món không còn trong danh sách thì RETURN toàn bộ và bỏ dòng. Món tăng phải đang "
                    + "hoạt động và đủ tồn; một món lỗi thì không ghi gì."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> replaceLines(
            @Parameter(description = "ID phiếu vật tư", required = true) @PathVariable Integer id,
            @Valid @RequestBody MaterialSlipLinesRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(ApiResponse.success("Đã sửa phiếu vật tư",
                materialSlipService.replaceLines(id, request, userDetails.getId())));
    }

    @AdminOnly
    @PostMapping("/material-slips/{id}/additional-issues")
    @Operation(
            summary = "Xuất thêm (phiếu RECEIVED hoặc RETURN_PENDING)",
            description = "quantity là số cộng thêm. Món đã có trên phiếu thì tăng issued của dòng cũ, món mới thì thêm "
                    + "dòng. Trừ tồn ngay bằng OUT gắn phiếu. Phiếu RETURN_PENDING có dòng mới thì lúc kiểm nhận phải gửi "
                    + "số đếm cho đủ mọi dòng."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> issueAdditional(
            @Parameter(description = "ID phiếu vật tư", required = true) @PathVariable Integer id,
            @Valid @RequestBody MaterialSlipLinesRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Đã xuất thêm vật tư",
                materialSlipService.issueAdditional(id, request, userDetails.getId())));
    }

    @AdminOnly
    @PatchMapping("/material-slips/{id}/confirm-return")
    @Operation(
            summary = "Kiểm nhận hàng trả (RETURN_PENDING → RETURNED)",
            description = "Nhập lại kho bằng giao dịch RETURN theo số trả của từng dòng. Không gửi lines thì dùng số "
                    + "Leader đã khai; gửi lines thì là số đếm lại, phải đủ mọi dòng và 0 ≤ returned ≤ issued (mã 9018). "
                    + "Dụng cụ hư / mất: số khớp số Leader khai thì đã có biên bản của Leader; Admin đếm khác thì bắt buộc "
                    + "biên bản trong note của request này (không lấy ghi chú cũ của phiếu)."
    )
    public ResponseEntity<ApiResponse<MaterialSlipResponse>> confirmReturn(
            @Parameter(description = "ID phiếu vật tư", required = true) @PathVariable Integer id,
            @Valid @RequestBody(required = false) ConfirmMaterialSlipReturnRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        MaterialSlipResponse response = materialSlipService.confirmReturn(id, request, userDetails.getId());
        return ResponseEntity.ok(ApiResponse.success("Đã kiểm nhận hàng trả", response));
    }
}
