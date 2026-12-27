package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.dto.response.HeldOrder;
import com.example.house_moving_service.modules.quotation.dto.response.RevisionSummary;
import com.example.house_moving_service.modules.quotation.dto.response.TripNeeds;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.enums.QuotationStatus;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class QuotationLookupServiceImpl implements QuotationLookupService {

    private final QuotationRepository quotationRepository;
    private final QuotationMapper quotationMapper;

    @Override
    @Transactional(readOnly = true)
    public Optional<EffectiveQuotation> findEffective(Integer bookingId) {
        return quotationRepository.findTopByBookingIdAndStatusOrderByVersionDesc(bookingId, QuotationStatus.ACCEPTED)
                .map(quotationMapper::toEffective);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPendingRevision(Integer bookingId) {
        return quotationRepository.existsByBookingIdAndStatusAndValidUntilIsNull(bookingId, QuotationStatus.SENT);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Integer> findPendingRevisionId(Integer bookingId) {
        return quotationRepository
                .findTopByBookingIdAndStatusAndValidUntilIsNullOrderByVersionDesc(bookingId, QuotationStatus.SENT)
                .map(Quotation::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isLatestRejected(Integer bookingId) {
        return quotationRepository.findTopByBookingIdOrderByVersionDesc(bookingId)
                .map(q -> q.getStatus() == QuotationStatus.REJECTED)
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RevisionSummary> findRevisions(Integer bookingId) {
        return quotationRepository.findAllByBookingIdAndValidUntilIsNullOrderByVersionDesc(bookingId).stream()
                .map(q -> RevisionSummary.builder()
                        .version(q.getVersion())
                        .status(q.getStatus())
                        .finalAmount(q.getFinalAmount())
                        .note(q.getNote())
                        .createdAt(q.getCreatedAt())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TripNeeds> findTripNeeds(Integer bookingId) {
        return findEffective(bookingId)
                .or(() -> quotationRepository.findTopByBookingIdAndStatusOrderByVersionDesc(bookingId, QuotationStatus.SENT)
                        .map(quotationMapper::toEffective))
                .map(TripNeeds::of);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HeldOrder> findHeldOrders() {
        return quotationRepository.findAllWithItemsByStatusAndBookingStatus(QuotationStatus.ACCEPTED,
                        BookingStatus.QUOTED_PENDING_SCHEDULE).stream()
                .map(q -> new HeldOrder(q.getBooking().getId(), q.getBooking().getDesiredStartAt(),
                        TripNeeds.of(quotationMapper.toEffective(q))))
                .toList();
    }
}
