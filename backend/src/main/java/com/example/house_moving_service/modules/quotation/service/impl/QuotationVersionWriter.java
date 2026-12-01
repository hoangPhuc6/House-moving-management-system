package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.modules.booking.service.BookingWorkflowService;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Lưu một version báo giá mới (SENT) từ kết quả engine, dùng chung cho gửi báo giá trọn gói, báo giá hệ thống thuê xe
 * và bản phát sinh / quyết toán. Người gọi phải khóa dòng đơn trước (lockForUpdate) để version không trùng.
 */
@Component
@Slf4j
@RequiredArgsConstructor
class QuotationVersionWriter {

    /** Bản cũ bị thay khi có version mới; bản ACCEPTED giữ hiệu lực tới khi version sau được chấp nhận. */
    private static final Set<QuotationStatus> REPLACED_BY_NEW_VERSION =
            EnumSet.of(QuotationStatus.SENT, QuotationStatus.REJECTED);

    private final QuotationRepository quotationRepository;
    private final BookingWorkflowService bookingWorkflowService;
    private final UserLookupService userLookupService;
    private final QuotationMapper quotationMapper;

    /**
     * @param surveyId    lần khảo sát làm căn cứ; null với thuê xe, bản phát sinh / quyết toán
     * @param createdBy   người lập; null = hệ thống
     * @param validUntil  hạn chốt và cọc; null = không hết hạn
     */
    Quotation saveNewVersion(Integer bookingId, PricingResult result, Integer surveyId, Long createdBy,
                             LocalDateTime validUntil, String note) {
        List<Quotation> replaced = quotationRepository.findAllByBookingIdAndStatusIn(bookingId, REPLACED_BY_NEW_VERSION);
        replaced.forEach(q -> q.setStatus(QuotationStatus.SUPERSEDED));
        quotationRepository.saveAll(replaced);

        Quotation quotation = Quotation.builder()
                .booking(bookingWorkflowService.getReference(bookingId))
                .version(quotationRepository.findMaxVersion(bookingId) + 1)
                .status(QuotationStatus.SENT)
                .surveyId(surveyId)
                .note(note)
                .validUntil(validUntil)
                .createdBy(createdBy != null ? userLookupService.getUserReference(createdBy) : null)
                .build();
        quotationMapper.applyResult(quotation, result);
        Quotation saved = quotationRepository.save(quotation);

        log.info("Saved quotation id: {} version {} for booking id: {} final amount {} (superseded {})",
                saved.getId(), saved.getVersion(), bookingId, saved.getFinalAmount(), replaced.size());
        return saved;
    }
}
