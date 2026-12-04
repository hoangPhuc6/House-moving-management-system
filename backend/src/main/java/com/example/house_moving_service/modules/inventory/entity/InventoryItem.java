package com.example.house_moving_service.modules.inventory.entity;

import com.example.house_moving_service.modules.catalog.entity.Service;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Hàng trong kho (một kho) kèm tồn hiện tại. stock chỉ được đổi qua InventoryLedger, luôn đi cùng một dòng
 * inventory_transactions; không nơi nào khác gọi setStock.
 */
@Entity
@Table(name = "inventory_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    // Vật tư bán cho khách trỏ tới dịch vụ PACKING (giá bán nằm ở đó); dụng cụ = null
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id", unique = true)
    private Service service;

    @Column(name = "name", nullable = false)
    private String name;

    // thùng, cuộn, chiếc, sợi...
    @Column(name = "unit", nullable = false, length = 50)
    private String unit;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 50)
    private InventoryItemKind kind;

    @Column(name = "stock", nullable = false)
    private int stock;

    // Dưới mức này thì cảnh báo tồn thấp
    @Column(name = "min_stock", nullable = false)
    private int minStock;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (this.isActive == null) {
            this.isActive = true;
        }
    }

    /** Tồn dưới mức tối thiểu. */
    public boolean isLowStock() {
        return this.stock < this.minStock;
    }
}
