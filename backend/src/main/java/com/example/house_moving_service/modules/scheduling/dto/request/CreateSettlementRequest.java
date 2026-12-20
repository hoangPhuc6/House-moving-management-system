package com.example.house_moving_service.modules.scheduling.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/**
 * Leader gửi quyết toán sau khi giao (field_stage ARRIVED). Mọi trường đều không bắt buộc: không đổi gì thì số quyết
 * toán là báo giá đang hiệu lực. Các lớp con dùng lại của {@link CreateRevisionRequest}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateSettlementRequest {

    /** Ghi chú quyết toán, hiện cho khách. */
    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    private String note;

    /**
     * Giờ làm thực tế. Bỏ trống = không đổi giờ tính tiền. Khác giờ hệ thống ghi (từ lúc bắt đầu làm) thì bắt buộc
     * hoursReason (engine kiểm).
     */
    @DecimalMin(value = "0.5", message = "Số giờ tối thiểu 0,5 giờ")
    private BigDecimal hours;

    @Size(max = 1000, message = "Lý do đổi giờ tối đa 1000 ký tự")
    private String hoursReason;

    /** Vật tư / dòng thực dùng khác báo giá (lineIndex theo thứ tự dòng của bản đang hiệu lực, đếm từ 0). */
    @Valid
    private List<CreateRevisionRequest.QuantityChangeLine> quantityChanges;

    /**
     * Số vật tư đã dùng theo dịch vụ (Leader không đọc được báo giá nên không gửi lineIndex). Ít hơn báo giá thì khách
     * chỉ trả phần đã dùng; nhiều hơn thì không đổi, phần thêm khai ở materials.
     */
    @Valid
    private List<CreateRevisionRequest.ServiceLine> materialUsage;

    @Valid
    private List<CreateRevisionRequest.ServiceLine> materials;

    @Valid
    private List<CreateRevisionRequest.ServiceLine> extras;

    /** Khoản ngoài bảng giá, bắt buộc note (engine kiểm). */
    @Valid
    private List<CreateRevisionRequest.OffCatalogLine> offCatalog;
}
