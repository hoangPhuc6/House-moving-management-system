package com.example.house_moving_service.modules.quotation.entity;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Một version báo giá của đơn. Số tiền, cọc và nhóm cột căn cứ chép từ PricingResult của engine giá.
 */
@Entity
@Table(
        name = "quotations",
        uniqueConstraints = @UniqueConstraint(name = "uq_quotations_booking_version", columnNames = {"booking_id", "version"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Quotation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    // Lần khảo sát làm căn cứ (trọn gói); null với đơn thuê xe và bản phát sinh / quyết toán.
    // Giữ id thay vì quan hệ để module báo giá không phụ thuộc entity của phần khảo sát.
    @Column(name = "survey_id")
    private Integer surveyId;

    @Column(name = "version", nullable = false)
    private Integer version;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private QuotationStatus status;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "final_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal finalAmount;

    @Column(name = "deposit_required", nullable = false, precision = 12, scale = 2)
    private BigDecimal depositRequired;

    @Column(name = "estimated_hours", nullable = false, precision = 4, scale = 1)
    private BigDecimal estimatedHours;

    // ---------- Căn cứ báo giá (PricingResult.basis) ----------

    @Column(name = "distance_km", precision = 10, scale = 2)
    private BigDecimal distanceKm;

    @Column(name = "depot_to_pickup_km", precision = 10, scale = 2)
    private BigDecimal depotToPickupKm;

    @Column(name = "depot_to_dropoff_km", precision = 10, scale = 2)
    private BigDecimal depotToDropoffKm;

    @Column(name = "service_radius_km", precision = 6, scale = 2)
    private BigDecimal serviceRadiusKm;

    @Column(name = "workers")
    private Integer workers;

    @Column(name = "floors_from")
    private Integer floorsFrom;

    @Column(name = "floors_to")
    private Integer floorsTo;

    @Column(name = "alley_from_m")
    private Integer alleyFromM;

    @Column(name = "alley_to_m")
    private Integer alleyToM;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    // Hạn chốt và cọc; null = không hết hạn (bản phát sinh / quyết toán lập sau khi đã cọc)
    @Column(name = "valid_until")
    private LocalDateTime validUntil;

    // Người lập; null = hệ thống (đơn thuê xe)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Thứ tự dòng phải giữ đúng như PricingResult.lines vì bản phát sinh đổi số lượng theo vị trí dòng
    @Builder.Default
    @OrderBy("id ASC")
    @OneToMany(mappedBy = "quotation", fetch = FetchType.LAZY, cascade = CascadeType.PERSIST)
    private List<QuotationItem> items = new ArrayList<>();

    public void addItem(QuotationItem item) {
        item.setQuotation(this);
        this.items.add(item);
    }

    @PrePersist
    public void prePersist() {
        if (this.discountAmount == null) {
            this.discountAmount = BigDecimal.ZERO;
        }
        if (this.status == null) {
            this.status = QuotationStatus.SENT;
        }
        if (this.version == null) {
            this.version = 1;
        }
    }
}
