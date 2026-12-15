package com.example.house_moving_service.modules.claim.service.impl;

import com.example.house_moving_service.modules.claim.dto.response.ClaimSummary;
import com.example.house_moving_service.modules.claim.enums.ClaimStatus;
import com.example.house_moving_service.modules.claim.repository.ClaimRepository;
import com.example.house_moving_service.modules.claim.service.ClaimLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ClaimLookupServiceImpl implements ClaimLookupService {

    private final ClaimRepository claimRepository;

    @Override
    @Transactional(readOnly = true)
    public ClaimSummary summarize(LocalDateTime from, LocalDateTime to) {
        // Đủ mọi trạng thái (0 khi không có) để frontend vẽ biểu đồ không phải tự bù
        Map<ClaimStatus, Long> byStatus = new EnumMap<>(ClaimStatus.class);
        for (ClaimStatus status : ClaimStatus.values()) {
            byStatus.put(status, 0L);
        }
        claimRepository.countByStatusBetween(from, to).forEach(row -> byStatus.put(row.getStatus(), row.getTotal()));
        return ClaimSummary.builder()
                .total(byStatus.values().stream().mapToLong(Long::longValue).sum())
                .byStatus(byStatus)
                .unresolved(claimRepository.countByStatusIn(ClaimStatus.UNRESOLVED))
                .approvedAmount(claimRepository.sumApprovedBetween(ClaimStatus.APPROVED, from, to))
                .build();
    }
}
