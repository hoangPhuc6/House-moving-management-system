package com.example.house_moving_service.modules.claim.repository.specification;

import com.example.house_moving_service.modules.claim.dto.request.ClaimFilterRequest;
import com.example.house_moving_service.modules.claim.entity.Claim;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClaimSpecification {

    public static Specification<Claim> filter(ClaimFilterRequest filter) {
        return (root, query, cb) -> {
            // Fetch đơn, người gửi, người duyệt khi không phải count query (tránh N+1 khi map response)
            boolean countQuery = query != null && (Long.class == query.getResultType() || long.class == query.getResultType());
            if (!countQuery) {
                root.fetch("booking", JoinType.INNER);
                root.fetch("reportedBy", JoinType.INNER);
                root.fetch("approvedBy", JoinType.LEFT);
            }
            if (filter == null) {
                return cb.conjunction();
            }
            List<Predicate> predicates = new ArrayList<>();
            if (filter.getStatus() != null) {
                predicates.add(cb.equal(root.get("status"), filter.getStatus()));
            }
            if (filter.getBookingId() != null) {
                predicates.add(cb.equal(root.get("booking").get("id"), filter.getBookingId()));
            }
            if (filter.getKeyword() != null && !filter.getKeyword().isBlank()) {
                Join<Object, Object> booking = root.join("booking", JoinType.INNER);
                predicates.add(cb.like(cb.lower(booking.get("bookingCode")),
                        "%" + filter.getKeyword().trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (filter.getFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.getFrom().atStartOfDay()));
            }
            if (filter.getTo() != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), filter.getTo().plusDays(1).atStartOfDay()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
