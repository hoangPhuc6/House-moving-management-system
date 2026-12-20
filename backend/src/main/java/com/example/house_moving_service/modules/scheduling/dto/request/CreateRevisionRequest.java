package com.example.house_moving_service.modules.scheduling.dto.request;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
 * Leader lập bản phát sinh tại điểm đi: đồ khách khai thiếu (thêm vào danh sách đồ) và thay đổi giá so với báo giá
 * đang hiệu lực. Trường nào null / rỗng là không đổi; phải có ít nhất một thay đổi về giá.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateRevisionRequest {

    /** Lý do phát sinh, hiện cho khách. */
    @NotBlank(message = "Lý do phát sinh không được để trống")
    @Size(max = 1000, message = "Lý do phát sinh tối đa 1000 ký tự")
    private String note;

    /** Đồ phát sinh, thêm vào danh sách đồ kèm tình trạng lúc bốc. */
    @Valid
    private List<NewItem> newItems;

    /** Số người bốc xếp mới, chưa tính tài xế; chỉ tăng (engine kiểm). */
    @Min(value = 1, message = "Số người tối thiểu là 1")
    private Integer workers;

    /** Số giờ ước lại; chỉ tăng (engine kiểm). */
    @DecimalMin(value = "0.5", message = "Số giờ tối thiểu 0,5 giờ")
    private BigDecimal estimatedHours;

    @Size(max = 1000, message = "Lý do đổi giờ tối đa 1000 ký tự")
    private String hoursReason;

    /** Đổi số lượng dòng của báo giá đang hiệu lực (lineIndex theo thứ tự dòng, đếm từ 0); 0 = bỏ dòng. */
    @Valid
    private List<QuantityChangeLine> quantityChanges;

    @Valid
    private List<ServiceLine> materials;

    @Valid
    private List<ServiceLine> extras;

    /** Khoản ngoài bảng giá (thường category SURCHARGE), bắt buộc note (engine kiểm). */
    @Valid
    private List<OffCatalogLine> offCatalog;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class NewItem {
        @NotBlank(message = "Tên đồ đạc không được để trống")
        @Size(max = 255, message = "Tên đồ đạc tối đa 255 ký tự")
        private String itemName;

        @NotNull(message = "Số lượng không được để trống")
        @Min(value = 1, message = "Số lượng phải từ 1 trở lên")
        private Integer quantity;

        private Boolean isFragile;
        private Boolean disassemblyRequired;

        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
        private String note;

        @NotBlank(message = "Phải ghi tình trạng lúc bốc của đồ phát sinh")
        @Size(max = 1000, message = "Tình trạng tối đa 1000 ký tự")
        private String pickupCondition;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QuantityChangeLine {
        @NotNull(message = "Vị trí dòng không được để trống")
        @Min(value = 0, message = "Vị trí dòng không được âm")
        private Integer lineIndex;

        @NotNull(message = "Số lượng không được để trống")
        @DecimalMin(value = "0", message = "Số lượng không được âm")
        private BigDecimal quantity;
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
