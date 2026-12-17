package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.quotation.dto.request.DraftItemCommand;
import com.example.house_moving_service.modules.quotation.dto.request.DraftItemSeed;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationDraftDto;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationItemDto;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import com.example.house_moving_service.modules.quotation.repository.QuotationItemRepository;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import com.example.house_moving_service.modules.quotation.service.QuotationDraftService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
@SuppressWarnings("removal")
public class QuotationDraftServiceImpl implements QuotationDraftService {

    private final QuotationRepository quotationRepository;
    private final QuotationItemRepository quotationItemRepository;
    private final QuotationMapper quotationMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void expireOpenQuotations(Integer bookingId, String reason) {
        List<Quotation> open = quotationRepository.findAllByBookingIdAndStatusIn(bookingId,
                EnumSet.of(QuotationStatus.SENT));
        if (open.isEmpty()) {
            return;
        }
        open.forEach(q -> q.setStatus(QuotationStatus.EXPIRED));
        quotationRepository.saveAll(open);
        log.info("Expired {} open quotation(s) of booking id: {} ({})", open.size(), bookingId, reason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @Deprecated
    public void expireDraft(Integer bookingId, String reason) {
        expireOpenQuotations(bookingId, reason);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasAcceptedQuotation(Integer bookingId) {
        return quotationRepository.existsByBookingIdAndStatus(bookingId, QuotationStatus.ACCEPTED);
    }

    // ---------- Bản nháp cũ ----------

    @Override
    @Deprecated(forRemoval = true)
    public QuotationDraftDto openDraftForSurvey(Integer bookingId, Integer surveyId, Long actorUserId,
                                                List<DraftItemSeed> seedFromBookingItems) {
        throw noDraft();
    }

    @Override
    @Deprecated(forRemoval = true)
    public Optional<QuotationDraftDto> findCurrentDraft(Integer bookingId) {
        return Optional.empty();
    }

    @Override
    @Transactional(readOnly = true)
    @Deprecated(forRemoval = true)
    public List<QuotationDraftDto> findHistory(Integer bookingId) {
        return quotationRepository.findAllByBookingIdOrderByVersionDesc(bookingId).stream()
                .map(quotationMapper::toDraftDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @Deprecated(forRemoval = true)
    public List<QuotationItemDto> listItems(Integer quotationId) {
        if (!quotationRepository.existsById(quotationId)) {
            throw new AppException(ErrorCode.ERR_QUOTATION_NOT_FOUND, quotationId);
        }
        return quotationItemRepository.findAllByQuotationIdOrderByIdAsc(quotationId).stream()
                .map(quotationMapper::toItemDto)
                .toList();
    }

    @Override
    @Deprecated(forRemoval = true)
    public QuotationItemDto addItem(Integer quotationId, DraftItemCommand command) {
        throw noDraft();
    }

    @Override
    @Deprecated(forRemoval = true)
    public QuotationItemDto updateItem(Integer quotationId, Integer itemId, DraftItemCommand command) {
        throw noDraft();
    }

    @Override
    @Deprecated(forRemoval = true)
    public void deleteItem(Integer quotationId, Integer itemId) {
        throw noDraft();
    }

    @Override
    @Transactional(readOnly = true)
    @Deprecated(forRemoval = true)
    public long countItems(Integer quotationId) {
        return quotationItemRepository.countByQuotationId(quotationId);
    }

    private static AppException noDraft() {
        log.warn("Called removed quotation draft API; survey items now live in survey_items (M4)");
        return new AppException(ErrorCode.ERR_QUOTATION_NOT_EDITABLE);
    }
}
