package com.example.house_moving_service.modules.feedback.repository.specification;

import com.example.house_moving_service.modules.feedback.dto.request.FeedbackFilterRequest;
import com.example.house_moving_service.modules.feedback.entity.BookingFeedback;
import jakarta.persistence.criteria.Fetch;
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
public final class FeedbackSpecification {

    public static Specification<BookingFeedback> filter(FeedbackFilterRequest filter) {
        return (root, query, cb) -> {
            boolean countQuery = query != null && (Long.class == query.getResultType() || long.class == query.getResultType());
            if (!countQuery) {
                root.fetch("booking", JoinType.INNER);
                Fetch<Object, Object> customer = root.fetch("customer", JoinType.INNER);
                customer.fetch("user", JoinType.LEFT);
            }
            if (filter == null) {
                return cb.conjunction();
            }
            List<Predicate> predicates = new ArrayList<>();
            if (filter.getStatus() != null) {
                predicates.add(cb.equal(root.get("status"), filter.getStatus()));
            }
            if (filter.getRating() != null) {
                predicates.add(cb.equal(root.get("rating"), filter.getRating()));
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
