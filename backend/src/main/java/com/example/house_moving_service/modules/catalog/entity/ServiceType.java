package com.example.house_moving_service.modules.catalog.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import com.example.house_moving_service.modules.catalog.enums.FeeCategory;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "service_types")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "services")
@EqualsAndHashCode(exclude = "services")
public class ServiceType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    // Gán khi tạo, không sửa được (DB unique)
    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, unique = true, length = 50, updatable = false)
    private ServiceTypeCode code;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @OneToMany(mappedBy = "serviceType", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    @Builder.Default
    private List<Service> services = new ArrayList<>();

    /**
     * Nhóm phí theo mô hình giá cũ, suy ra từ code (bảng không còn cột fee_category).
     * Chỉ để SurchargePricingResolver chạy tạm; xóa cùng FeeCategory.
     */
    @Deprecated(forRemoval = true)
    @SuppressWarnings("removal")
    @Transient
    public FeeCategory getFeeCategory() {
        if (code == null) {
            return FeeCategory.TRANSPORT;
        }
        return switch (code) {
            case LABOR -> FeeCategory.LABOR;
            case PACKING -> FeeCategory.MATERIAL;
            case ASSEMBLY -> FeeCategory.TECHNICAL;
            case SURCHARGE -> FeeCategory.TERRAIN;
        };
    }
}
