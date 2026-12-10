package com.example.house_moving_service.modules.inventory.repository;

import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

// Chỉ INSERT (qua InventoryLedger) và đọc; không gọi delete / sửa dòng đã ghi.
// Lọc theo itemId, txnType, bookingId, slipId, khoảng createdAt: InventoryTransactionSpecification
@Repository
public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, Integer>,
        JpaSpecificationExecutor<InventoryTransaction> {

    /** Tổng delta (có dấu) của một loại giao dịch. */
    interface TypeTotal {
        InventoryTxnType getType();

        Long getTotal();
    }

    /** Họ tên người thao tác (chỉ lấy cột, không tải entity User). */
    interface ActorName {
        Long getId();

        String getFullName();
    }

    // Truy vấn vô hướng: một câu cho cả trang lịch sử, không tải entity User
    @Query("SELECT u.id AS id, u.fullName AS fullName FROM User u WHERE u.id IN :ids")
    List<ActorName> findActorNames(@Param("ids") Collection<Long> ids);

    // Tổng delta theo loại giao dịch của một hàng kho, created_at trong [from, toExclusive)
    @Query("SELECT t.txnType AS type, SUM(t.delta) AS total FROM InventoryTransaction t "
            + "WHERE t.item.id = :itemId AND t.createdAt >= :from AND t.createdAt < :toExclusive "
            + "GROUP BY t.txnType")
    List<TypeTotal> sumDeltaByType(@Param("itemId") Integer itemId,
                                   @Param("from") LocalDateTime from,
                                   @Param("toExclusive") LocalDateTime toExclusive);
}
