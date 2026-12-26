package com.example.house_moving_service.modules.quotation.dto.request;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/**
 * Gửi báo giá trọn gói sau khảo sát. Giống đầu vào xem trước giá (POST /api/v1/pricing/preview) nhưng không có km:
 * km lấy từ lộ trình của đơn (booking_routes), trừ khi người lập chốt lại số km ở distanceKm. Kiểm tra chi tiết (loại xe, sức chở, vật tư, khoản ngoài bảng giá,
 * giảm giá...) do engine giá làm và trả mã lỗi 3xxx.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateQuoteRequest {

    /** Km điểm đi → điểm đến người lập chốt lại; trống = giữ số hệ thống tính lúc đặt đơn. */
    @DecimalMin(value = "0.1", message = "Quãng đường tối thiểu 0,1 km")
    @DecimalMax(value = "2000", message = "Quãng đường tối đa 2.000 km")
    private BigDecimal distanceKm;

    @NotEmpty(message = "Phải chọn ít nhất 1 xe")
    @Valid
    private List<VehicleLine> vehicles;

    /** Tổng số người đi, gồm tài xế. */
    @NotNull(message = "Số người không được để trống")
    @Min(value = 0, message = "Số người không được âm")
    private Integer workers;

    @NotNull(message = "Số giờ ước tính không được để trống")
    @DecimalMin(value = "0.5", message = "Số giờ ước tính tối thiểu 0,5 giờ")
    private BigDecimal estimatedHours;

    @Min(value = 0, message = "Số lầu không được âm")
    private Integer floorsFrom;

    @Min(value = 0, message = "Số lầu không được âm")
    private Integer floorsTo;

    @Min(value = 0, message = "Số mét hẻm không được âm")
    private Integer alleyFromM;

    @Min(value = 0, message = "Số mét hẻm không được âm")
    private Integer alleyToM;

    @Valid
    private List<ServiceLine> materials;

    @Valid
    private List<ServiceLine> extras;

    @Valid
    private List<OffCatalogLine> offCatalog;

    /** Chỉ Điều phối / Admin được nhập; 0 ≤ giảm ≤ tổng (engine kiểm). */
    @DecimalMin(value = "0", message = "Số tiền giảm không được âm")
    private BigDecimal discountAmount;

    @Size(max = 1000, message = "Ghi chú báo giá không được vượt quá 1000 ký tự")
    private String note;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class VehicleLine {
        @NotNull(message = "Loại xe không được để trống")
        private Integer vehicleTypeId;

        @NotNull(message = "Số xe không được để trống")
        @Min(value = 1, message = "Số xe tối thiểu là 1")
        private Integer quantity;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ServiceLine {
        @NotNull(message = "Dịch vụ không được để trống")
        private Integer serviceId;

        @NotNull(message = "Số lượng không được để trống")
        private BigDecimal quantity;

        @Size(max = 1000, message = "Ghi chú không được vượt quá 1000 ký tự")
        private String note;
    }

    /** Khoản ngoài bảng giá; engine kiểm tên, số lượng, đơn giá và bắt buộc note. */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class OffCatalogLine {
        private String name;
        private QuoteItemCategory category;
        private String unit;
        private BigDecimal quantity;
        private BigDecimal unitPrice;
        private String note;
    }
}
