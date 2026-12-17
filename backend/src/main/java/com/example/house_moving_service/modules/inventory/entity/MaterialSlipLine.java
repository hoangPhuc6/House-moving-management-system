package com.example.house_moving_service.modules.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * Một món trên phiếu vật tư (mỗi món một dòng, service tự chặn trùng). returned = null nghĩa là chưa trả; chỉ tính hàng
 * còn dùng được. Vật tư: đã dùng = issued − returned. Dụng cụ: hư / mất = issued − returned.
 */
@Entity
@Table(name = "material_slip_lines")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaterialSlipLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slip_id", nullable = false, updatable = false)
    private MaterialSlip slip;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_item_id", nullable = false, updatable = false)
    private InventoryItem item;

    @Column(name = "issued", nullable = false)
    private int issued;

    @Column(name = "returned")
    private Integer returned;
}
