package com.example.house_moving_service.modules.inventory.entity;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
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
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Sổ nhật ký kho: mỗi lần tồn thay đổi ghi một dòng, chỉ INSERT, không bao giờ UPDATE / DELETE (@Immutable, không có
 * setter). Sai thì ghi giao dịch mới. Chỉ InventoryLedger tạo dòng mới.
 * delta có dấu (IN / RETURN dương, OUT âm, ADJUST = tồn kiểm − tồn cũ); stockAfter là tồn sau giao dịch để đối soát.
 */
@Entity
@Immutable
@Table(name = "inventory_transactions")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_item_id", nullable = false, updatable = false)
    private InventoryItem item;

    @Enumerated(EnumType.STRING)
    @Column(name = "txn_type", nullable = false, length = 50, updatable = false)
    private InventoryTxnType txnType;

    @Column(name = "delta", nullable = false, updatable = false)
    private int delta;

    @Column(name = "stock_after", nullable = false, updatable = false)
    private int stockAfter;

    // Lấy từ phiếu vật tư, không nhận từ request
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", updatable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slip_id", updatable = false)
    private MaterialSlip slip;

    // Chỉ dùng để ghi (gán bằng UserLookupService.getUserReference). Không đọc qua quan hệ này: tải User kéo theo
    // Staff / Customer (OneToOne mappedBy luôn tải ngay) đang lệch schema v4
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", updatable = false)
    private User createdBy;

    // Cùng cột created_by, chỉ đọc: lấy id người thao tác mà không tải User
    @Column(name = "created_by", insertable = false, updatable = false)
    private Long createdById;

    @Column(name = "note", columnDefinition = "text", updatable = false)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
