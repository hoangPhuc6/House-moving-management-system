package com.example.house_moving_service.modules.quotation.entity;

import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Một dòng tiền của báo giá, chép từ một phần tử PricingResult.lines.
 * vehicle_type_id, service_id giữ dạng id (không quan hệ) vì dòng chỉ chụp lại giá lúc lập, không đọc ngược loại xe / dịch vụ.
 */
@Entity
@Table(name = "quotation_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuotationItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quotation_id", nullable = false)
    private Quotation quotation;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 50)
    private QuoteItemCategory category;

    // Bắt buộc với VEHICLE, OUT_OF_AREA
    @Column(name = "vehicle_type_id")
    private Integer vehicleTypeId;

    // Các category khác; null = khoản ngoài bảng giá hoặc dòng xe
    @Column(name = "service_id")
    private Integer serviceId;

    @Column(name = "item_name", nullable = false, length = 255)
    private String itemName;

    @Column(name = "unit", length = 50)
    private String unit;

    // Thập phân cho người·giờ (ví dụ 4,5)
    @Column(name = "quantity", nullable = false, precision = 10, scale = 2)
    private BigDecimal quantity;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "line_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineAmount;

    @Builder.Default
    @Column(name = "is_off_catalog", nullable = false)
    private boolean offCatalog = false;

    // Diễn giải cách tính; khoản ngoài bảng giá bắt buộc có
    @Column(name = "note", columnDefinition = "text")
    private String note;
}
