package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.inventory.dto.request.AdjustInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.DamageInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ImportInventoryItemRequest;
import com.example.house_moving_service.modules.inventory.dto.request.ImportInventoryRequest;
import com.example.house_moving_service.modules.inventory.dto.request.InventoryTransactionFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialHistoryFilterRequest;
import com.example.house_moving_service.modules.inventory.dto.response.InventoryTransactionResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialHistoryResponse;
import com.example.house_moving_service.modules.inventory.dto.response.MaterialResponse;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import com.example.house_moving_service.modules.inventory.enums.InventoryTxnType;
import com.example.house_moving_service.modules.inventory.mapper.InventoryTransactionMapper;
import com.example.house_moving_service.modules.inventory.mapper.MaterialMapper;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.InventoryTransactionRepository;
import com.example.house_moving_service.modules.inventory.repository.specification.InventoryTransactionSpecification;
import com.example.house_moving_service.modules.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {

    // Mới nhất trước; id phá hòa khi trùng created_at
    static final Sort DEFAULT_TRANSACTION_SORT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    // Mốc thay cho from / to không truyền khi tính tổng (query tổng cần đủ hai mốc)
    private static final LocalDateTime MIN_TIME = LocalDate.of(1970, 1, 1).atStartOfDay();
    private static final LocalDateTime MAX_TIME = LocalDate.of(9999, 1, 1).atStartOfDay();

    private final InventoryLedger inventoryLedger;
    private final InventoryTransactionMapper transactionMapper;
    private final InventoryItemRepository itemRepository;
    private final MaterialMapper materialMapper;
    private final InventoryTransactionRepository transactionRepository;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<InventoryTransactionResponse> importStock(ImportInventoryRequest request, Long actorUserId) {
        List<ImportInventoryItemRequest> items = request.getItems().stream()
                .sorted(Comparator.comparing(ImportInventoryItemRequest::getInventoryItemId))
                .toList();
        InventoryRequestChecks.requireDistinct(
                items.stream().map(ImportInventoryItemRequest::getInventoryItemId).toList(), "inventoryItemId");
        items.forEach(item -> InventoryRequestChecks.requirePositiveQuantity(item.getQuantity()));

        // Khóa và kiểm hết mọi món trước (id tăng dần) rồi mới ghi, để một món lỗi thì không món nào được nhập
        for (ImportInventoryItemRequest item : items) {
            InventoryRequestChecks.requireActive(inventoryLedger.lockItem(item.getInventoryItemId()));
        }

        String note = InventoryRequestChecks.trimToNull(request.getNote());
        List<InventoryTransaction> posted = new ArrayList<>(items.size());
        for (ImportInventoryItemRequest item : items) {
            posted.add(inventoryLedger.post(InventoryLedger.Entry.builder()
                    .itemId(item.getInventoryItemId())
                    .type(InventoryTxnType.IN)
                    .delta(item.getQuantity())
                    .note(note)
                    .actorUserId(actorUserId)
                    .build()));
        }
        return toResponses(posted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InventoryTransactionResponse writeOffDamaged(DamageInventoryRequest request, Long actorUserId) {
        InventoryRequestChecks.requirePositiveQuantity(request.getQuantity());
        String note = InventoryRequestChecks.trimToNull(request.getNote());
        if (note == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "xuất hủy bắt buộc ghi lý do");
        }
        InventoryItem item = inventoryLedger.lockItem(request.getInventoryItemId());
        InventoryRequestChecks.requireActive(item);
        inventoryLedger.requireAvailable(item, request.getQuantity());

        // Hủy hàng hư trong kho: OUT không gắn phiếu, note bắt buộc
        return toResponse(inventoryLedger.post(InventoryLedger.Entry.builder()
                .itemId(item.getId())
                .type(InventoryTxnType.OUT)
                .delta(-request.getQuantity())
                .note(note)
                .actorUserId(actorUserId)
                .build()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InventoryTransactionResponse adjust(AdjustInventoryRequest request, Long actorUserId) {
        if (request.getActualQuantity() == null || request.getActualQuantity() < 0) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "số lượng thực tế không được âm");
        }
        String note = InventoryRequestChecks.trimToNull(request.getNote());
        if (note == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "kiểm kê bắt buộc ghi lý do");
        }
        // Khóa trước rồi mới đọc tồn để chênh lệch tính trên số mới nhất. Hàng đang tắt vẫn kiểm kê được
        InventoryItem item = inventoryLedger.lockItem(request.getInventoryItemId());
        // actual ≥ 0 và stock ≥ 0 nên hiệu luôn nằm trong int
        int delta = request.getActualQuantity() - item.getStock();
        if (delta == 0) {
            throw new AppException(ErrorCode.ERR_INVENTORY_ADJUST_NO_CHANGE);
        }

        return toResponse(inventoryLedger.post(InventoryLedger.Entry.builder()
                .itemId(item.getId())
                .type(InventoryTxnType.ADJUST)
                .delta(delta)
                .note(note)
                .actorUserId(actorUserId)
                .build()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<MaterialResponse> getLowStock() {
        return itemRepository.findActiveLowStock().stream().map(materialMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MaterialHistoryResponse getMaterialHistory(Integer itemId, MaterialHistoryFilterRequest filter,
                                                      Pageable pageable) {
        InventoryItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_MATERIAL_NOT_FOUND, itemId));
        MaterialHistoryFilterRequest f = filter != null ? filter : new MaterialHistoryFilterRequest();

        PageResponse<InventoryTransactionResponse> transactions = searchTransactions(
                InventoryTransactionFilterRequest.builder()
                        .itemId(itemId).txnType(f.getTxnType()).from(f.getFrom()).to(f.getTo())
                        .build(),
                pageable);

        // Đủ mọi loại để client không phải kiểm thiếu khóa; lọc theo loại thì các loại khác = 0
        Map<InventoryTxnType, Long> totals = new EnumMap<>(InventoryTxnType.class);
        for (InventoryTxnType type : InventoryTxnType.values()) {
            totals.put(type, 0L);
        }
        LocalDateTime from = f.getFrom() != null ? f.getFrom().atStartOfDay() : MIN_TIME;
        LocalDateTime toExclusive = f.getTo() != null ? f.getTo().plusDays(1).atStartOfDay() : MAX_TIME;
        for (InventoryTransactionRepository.TypeTotal row
                : transactionRepository.sumDeltaByType(itemId, from, toExclusive)) {
            if (f.getTxnType() == null || f.getTxnType() == row.getType()) {
                totals.put(row.getType(), row.getTotal() != null ? row.getTotal() : 0L);
            }
        }

        return MaterialHistoryResponse.builder()
                .material(materialMapper.toResponse(item))
                .totals(totals)
                .transactions(transactions)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InventoryTransactionResponse> searchTransactions(InventoryTransactionFilterRequest filter,
                                                                         Pageable pageable) {
        Pageable sorted = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), DEFAULT_TRANSACTION_SORT);
        Page<InventoryTransaction> page = transactionRepository
                .findAll(InventoryTransactionSpecification.filter(filter), sorted);
        Map<Long, String> names = actorNames(page.getContent());
        return PageResponse.from(page.map(tx -> transactionMapper.toResponse(tx, actorName(names, tx))));
    }

    private InventoryTransactionResponse toResponse(InventoryTransaction tx) {
        return toResponses(List.of(tx)).get(0);
    }

    private List<InventoryTransactionResponse> toResponses(List<InventoryTransaction> transactions) {
        Map<Long, String> names = actorNames(transactions);
        return transactions.stream()
                .map(tx -> transactionMapper.toResponse(tx, actorName(names, tx)))
                .toList();
    }

    // Giao dịch không có người thao tác thì null (Map.of() không nhận khóa null)
    private static String actorName(Map<Long, String> names, InventoryTransaction tx) {
        Long actorId = InventoryTransactionMapper.actorId(tx);
        return actorId != null ? names.get(actorId) : null;
    }

    // Tên hiển thị người thao tác theo id, một truy vấn cho cả trang. Tạm thời là email (TODO(P-03): họ tên)
    private Map<Long, String> actorNames(List<InventoryTransaction> transactions) {
        Set<Long> ids = transactions.stream()
                .map(InventoryTransactionMapper::actorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        for (InventoryTransactionRepository.ActorEmail row : transactionRepository.findActorEmails(ids)) {
            names.put(row.getId(), row.getEmail());
        }
        return names;
    }
}
