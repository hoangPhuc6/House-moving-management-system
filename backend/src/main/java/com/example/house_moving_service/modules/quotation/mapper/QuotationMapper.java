package com.example.house_moving_service.modules.quotation.mapper;

import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationBasisResponse;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationDraftDto;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationItemDto;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationItemResponse;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.entity.QuotationItem;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class QuotationMapper {

    /**
     * Chép kết quả engine vào báo giá: tiền, cọc, giờ, căn cứ và các dòng (giữ đúng thứ tự PricingResult.lines).
     */
    public void applyResult(Quotation quotation, PricingResult result) {
        quotation.setAmount(result.amount());
        quotation.setDiscountAmount(result.discountAmount());
        quotation.setFinalAmount(result.finalAmount());
        quotation.setDepositRequired(result.depositRequired());

        PricingResult.Basis basis = result.basis();
        quotation.setEstimatedHours(basis.estimatedHours());
        quotation.setDistanceKm(basis.distanceKm());
        quotation.setDepotToPickupKm(basis.depotToPickupKm());
        quotation.setDepotToDropoffKm(basis.depotToDropoffKm());
        quotation.setServiceRadiusKm(basis.serviceRadiusKm());
        quotation.setWorkers(basis.workers());
        quotation.setFloorsFrom(basis.floorsFrom());
        quotation.setFloorsTo(basis.floorsTo());
        quotation.setAlleyFromM(basis.alleyFromM());
        quotation.setAlleyToM(basis.alleyToM());

        for (PricingResult.Line line : result.lines()) {
            quotation.addItem(toItem(line));
        }
    }

    public QuotationItem toItem(PricingResult.Line line) {
        return QuotationItem.builder()
                .category(line.category())
                .vehicleTypeId(line.vehicleTypeId())
                .serviceId(line.serviceId())
                .itemName(line.itemName())
                .unit(line.unit())
                .quantity(line.quantity())
                .unitPrice(line.unitPrice())
                .lineAmount(line.lineAmount())
                .offCatalog(line.isOffCatalog())
                .note(line.note())
                .build();
    }

    /**
     * Dựng lại kết quả engine từ một báo giá đã lưu (làm "bản trước" cho QuotePricingService.reprice).
     * Các dòng phải theo id tăng dần (Quotation.items đã @OrderBy).
     */
    public PricingResult toPricingResult(Quotation quotation) {
        List<PricingResult.Line> lines = new ArrayList<>();
        for (QuotationItem item : quotation.getItems()) {
            lines.add(PricingResult.Line.builder()
                    .category(item.getCategory())
                    .vehicleTypeId(item.getVehicleTypeId())
                    .serviceId(item.getServiceId())
                    .itemName(item.getItemName())
                    .unit(item.getUnit())
                    .quantity(item.getQuantity())
                    .unitPrice(item.getUnitPrice())
                    .lineAmount(item.getLineAmount())
                    .isOffCatalog(item.isOffCatalog())
                    .note(item.getNote())
                    .build());
        }
        return PricingResult.builder()
                .lines(lines)
                .amount(quotation.getAmount())
                .discountAmount(quotation.getDiscountAmount())
                .finalAmount(quotation.getFinalAmount())
                .depositRequired(quotation.getDepositRequired())
                .basis(PricingResult.Basis.builder()
                        .distanceKm(quotation.getDistanceKm())
                        .depotToPickupKm(quotation.getDepotToPickupKm())
                        .depotToDropoffKm(quotation.getDepotToDropoffKm())
                        .serviceRadiusKm(quotation.getServiceRadiusKm())
                        .workers(orZero(quotation.getWorkers()))
                        .estimatedHours(quotation.getEstimatedHours())
                        .floorsFrom(orZero(quotation.getFloorsFrom()))
                        .floorsTo(orZero(quotation.getFloorsTo()))
                        .alleyFromM(orZero(quotation.getAlleyFromM()))
                        .alleyToM(orZero(quotation.getAlleyToM()))
                        .build())
                .build();
    }

    public EffectiveQuotation toEffective(Quotation quotation) {
        List<EffectiveQuotation.Line> lines = new ArrayList<>();
        List<QuotationItem> items = quotation.getItems();
        for (int i = 0; i < items.size(); i++) {
            QuotationItem item = items.get(i);
            lines.add(EffectiveQuotation.Line.builder()
                    .id(item.getId())
                    .lineIndex(i)
                    .category(item.getCategory())
                    .vehicleTypeId(item.getVehicleTypeId())
                    .serviceId(item.getServiceId())
                    .itemName(item.getItemName())
                    .unit(item.getUnit())
                    .quantity(item.getQuantity())
                    .unitPrice(item.getUnitPrice())
                    .lineAmount(item.getLineAmount())
                    .offCatalog(item.isOffCatalog())
                    .note(item.getNote())
                    .build());
        }
        return EffectiveQuotation.builder()
                .id(quotation.getId())
                .bookingId(quotation.getBooking() != null ? quotation.getBooking().getId() : null)
                .version(quotation.getVersion())
                .amount(quotation.getAmount())
                .discountAmount(quotation.getDiscountAmount())
                .finalAmount(quotation.getFinalAmount())
                .depositRequired(quotation.getDepositRequired())
                .estimatedHours(quotation.getEstimatedHours())
                .workers(quotation.getWorkers())
                .lines(lines)
                .build();
    }

    /** @param createdByNames họ tên người lập theo users.id (có thể thiếu) */
    public QuotationResponse toResponse(Quotation quotation, Map<Long, String> createdByNames) {
        if (quotation == null) {
            return null;
        }
        Long createdById = quotation.getCreatedBy() != null ? quotation.getCreatedBy().getId() : null;
        return QuotationResponse.builder()
                .id(quotation.getId())
                .bookingId(quotation.getBooking() != null ? quotation.getBooking().getId() : null)
                .bookingCode(quotation.getBooking() != null ? quotation.getBooking().getBookingCode() : null)
                .version(quotation.getVersion())
                .status(quotation.getStatus())
                .surveyId(quotation.getSurveyId())
                .amount(quotation.getAmount())
                .discountAmount(quotation.getDiscountAmount())
                .finalAmount(quotation.getFinalAmount())
                .depositRequired(quotation.getDepositRequired())
                .estimatedHours(quotation.getEstimatedHours())
                .basis(QuotationBasisResponse.builder()
                        .distanceKm(quotation.getDistanceKm())
                        .depotToPickupKm(quotation.getDepotToPickupKm())
                        .depotToDropoffKm(quotation.getDepotToDropoffKm())
                        .serviceRadiusKm(quotation.getServiceRadiusKm())
                        .workers(quotation.getWorkers())
                        .floorsFrom(quotation.getFloorsFrom())
                        .floorsTo(quotation.getFloorsTo())
                        .alleyFromM(quotation.getAlleyFromM())
                        .alleyToM(quotation.getAlleyToM())
                        .build())
                .note(quotation.getNote())
                .validUntil(quotation.getValidUntil())
                .createdById(createdById)
                .createdByName(createdById != null && createdByNames != null ? createdByNames.get(createdById) : null)
                .acceptedAt(quotation.getAcceptedAt())
                .createdAt(quotation.getCreatedAt())
                .items(quotation.getItems() == null ? List.of()
                        : quotation.getItems().stream().map(this::toItemResponse).toList())
                .build();
    }

    public QuotationItemResponse toItemResponse(QuotationItem item) {
        return QuotationItemResponse.builder()
                .id(item.getId())
                .category(item.getCategory())
                .vehicleTypeId(item.getVehicleTypeId())
                .serviceId(item.getServiceId())
                .itemName(item.getItemName())
                .unit(item.getUnit())
                .quantity(item.getQuantity())
                .unitPrice(item.getUnitPrice())
                .lineAmount(item.getLineAmount())
                .isOffCatalog(item.isOffCatalog())
                .note(item.getNote())
                .build();
    }

    // ---------- Phần bản nháp cũ (QuotationDraftService), xóa khi M4 thôi gọi ----------

    /** @deprecated Schema mới không còn bản nháp; xóa cùng QuotationDraftService.findHistory. */
    @Deprecated(forRemoval = true)
    public QuotationDraftDto toDraftDto(Quotation quotation) {
        if (quotation == null) {
            return null;
        }
        return QuotationDraftDto.builder()
                .id(quotation.getId())
                .bookingId(quotation.getBooking() != null ? quotation.getBooking().getId() : null)
                .version(quotation.getVersion())
                .status(quotation.getStatus())
                .note(quotation.getNote())
                .createdAt(quotation.getCreatedAt())
                .build();
    }

    /**
     * Dòng báo giá dạng cũ cho phần khảo sát chưa chuyển: dòng tiền không còn thông tin đồ đạc nên các cờ để null,
     * số lượng làm tròn xuống số nguyên.
     *
     * @deprecated Đồ đạc chuyển sang survey_items (M4); xóa cùng QuotationDraftService.listItems.
     */
    @Deprecated(forRemoval = true)
    public QuotationItemDto toItemDto(QuotationItem item) {
        if (item == null) {
            return null;
        }
        return QuotationItemDto.builder()
                .id(item.getId())
                .quotationId(item.getQuotation() != null ? item.getQuotation().getId() : null)
                .itemName(item.getItemName())
                .quantity(item.getQuantity() != null ? item.getQuantity().intValue() : null)
                .unit(item.getUnit())
                .unitPrice(item.getUnitPrice())
                .lineAmount(item.getLineAmount())
                .note(item.getNote())
                .build();
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }
}
