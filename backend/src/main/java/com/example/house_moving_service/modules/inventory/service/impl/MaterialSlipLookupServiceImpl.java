package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;
import com.example.house_moving_service.modules.inventory.repository.InventoryItemRepository;
import com.example.house_moving_service.modules.inventory.repository.MaterialSlipRepository;
import com.example.house_moving_service.modules.inventory.service.MaterialSlipLookupService;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MaterialSlipLookupServiceImpl implements MaterialSlipLookupService {

    private final MaterialSlipRepository slipRepository;
    private final InventoryItemRepository itemRepository;
    private final QuotationLookupService quotationLookupService;

    @Override
    @Transactional(readOnly = true)
    public boolean isSlipReturned(Integer bookingId) {
        return bookingId != null && slipRepository.existsByBookingIdAndStatus(bookingId, MaterialSlipStatus.RETURNED);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasSlip(Integer bookingId) {
        return bookingId != null && slipRepository.existsByBookingId(bookingId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean needsPickup(Integer bookingId) {
        return hasSlip(bookingId) || (bookingId != null && quotationLookupService.findEffective(bookingId)
                .map(this::hasStockedMaterial).orElse(false));
    }

    // Cùng điều kiện với gợi ý phiếu của Admin (MaterialSlipServiceImpl.matchQuotation): vật tư ngoài danh mục hoặc chưa
    // gắn hàng kho thì Admin không có gì để xuất, bắt đội chờ là chuyến kẹt
    private boolean hasStockedMaterial(EffectiveQuotation quotation) {
        Set<Integer> serviceIds = quotation.lines().stream()
                .filter(l -> l.category() == QuoteItemCategory.MATERIAL && l.serviceId() != null
                        && l.quantity() != null && l.quantity().signum() > 0)
                .map(EffectiveQuotation.Line::serviceId)
                .collect(Collectors.toSet());
        return !serviceIds.isEmpty() && !itemRepository.findAllByServiceIdIn(serviceIds).isEmpty();
    }
}
