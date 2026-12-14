package com.example.house_moving_service.modules.quotation.service.impl;

import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.quotation.entity.Quotation;
import com.example.house_moving_service.modules.quotation.mapper.QuotationMapper;
import com.example.house_moving_service.modules.quotation.repository.QuotationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Dựng QuotationResponse kèm tên người lập (đọc users.full_name một lần cho cả danh sách). */
@Component
@RequiredArgsConstructor
class QuotationResponseAssembler {

    private final QuotationRepository quotationRepository;
    private final QuotationMapper quotationMapper;

    QuotationResponse toResponse(Quotation quotation) {
        return toResponses(List.of(quotation)).get(0);
    }

    List<QuotationResponse> toResponses(List<Quotation> quotations) {
        Set<Long> creatorIds = new LinkedHashSet<>();
        quotations.stream()
                .map(Quotation::getCreatedBy)
                .filter(Objects::nonNull)
                .forEach(user -> creatorIds.add(user.getId()));

        Map<Long, String> names = new HashMap<>();
        if (!creatorIds.isEmpty()) {
            quotationRepository.findUserNames(creatorIds).forEach(row -> names.put(row.getId(), row.getFullName()));
        }
        return quotations.stream().map(q -> quotationMapper.toResponse(q, names)).toList();
    }
}
