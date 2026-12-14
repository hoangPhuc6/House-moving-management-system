package com.example.house_moving_service.modules.inventory.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.inventory.dto.request.AdjustInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.DamageInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ImportInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.InventoryTransactionFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialHistoryFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.response.InventoryTransactionResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialHistoryResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

/** Thao tác kho không gắn phiếu (nhập kho, hủy hàng hư, kiểm kê) và tra cứu tồn / lịch sử. */
public interface InventoryService {

    /**
     * Nhập kho: mỗi món một giao dịch IN (+quantity), cả phiếu trong một transaction.
     * Trả giao dịch theo inventoryItemId tăng dần (thứ tự khóa).
     */
    List<InventoryTransactionResponse> importStock(ImportInventoryRequest request, Long actorUserId);

    /** Hủy hàng hư ngay trong kho: OUT không gắn phiếu, delta = −quantity, không vượt tồn, bắt buộc lý do. */
    InventoryTransactionResponse writeOffDamaged(DamageInventoryRequest request, Long actorUserId);

    /**
     * Kiểm kê: ghi ADJUST với delta = actualQuantity − stock, bắt buộc lý do.
     * Không lệch → ERR_INVENTORY_ADJUST_NO_CHANGE.
     */
    InventoryTransactionResponse adjust(AdjustInventoryRequest request, Long actorUserId);

    /** Hàng đang hoạt động có tồn < tồn tối thiểu, thiếu nhiều nhất trước. */
    List<MaterialResponse> getLowStock();

    /**
     * Lịch sử giao dịch của một hàng kho: thông tin + tồn hiện tại, tổng delta theo loại trong khoảng lọc, trang giao
     * dịch (không truyền sort thì mới nhất trước). Không có hàng → ERR_MATERIAL_NOT_FOUND.
     */
    MaterialHistoryResponse getMaterialHistory(Integer itemId, MaterialHistoryFilterRequest filter, Pageable pageable);

    /** Tra cứu giao dịch toàn kho; không truyền sort thì mới nhất trước (created_at desc, id desc). */
    PageResponse<InventoryTransactionResponse> searchTransactions(InventoryTransactionFilterRequest filter,
                                                                  Pageable pageable);
}
