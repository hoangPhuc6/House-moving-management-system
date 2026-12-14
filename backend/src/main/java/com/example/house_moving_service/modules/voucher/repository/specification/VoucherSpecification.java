package com.example.house_moving_service.modules.voucher.repository.specification;

import com.example.house_moving_service.modules.voucher.dto.request.VoucherFilterRequest;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VoucherSpecification {

    public static Specification<Voucher> filter(VoucherFilterRequest filter, LocalDateTime now) {
        return (root, query, cb) -> {
            if (filter == null) {
                return cb.conjunction();
            }

            List<Predicate> predicates = new ArrayList<>();

            if (filter.getKeyword() != null && !filter.getKeyword().isBlank()) {
                String pattern = "%" + escapeLike(filter.getKeyword().trim().toUpperCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.upper(root.get("code")), pattern, '\\'),
                        cb.like(cb.upper(root.get("name")), pattern, '\\')));
            }
            if (filter.getIsActive() != null) {
                predicates.add(cb.equal(root.get("isActive"), filter.getIsActive()));
            }
            if (filter.getPeriod() != null) {
                predicates.add(switch (filter.getPeriod()) {
                    case UPCOMING -> cb.greaterThan(root.get("startsAt"), now);
                    case RUNNING -> cb.and(
                            cb.lessThanOrEqualTo(root.get("startsAt"), now),
                            cb.greaterThanOrEqualTo(root.get("endsAt"), now));
                    case ENDED -> cb.lessThan(root.get("endsAt"), now);
                });
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // Người dùng gõ % hoặc _ thì tìm đúng ký tự đó, không coi là wildcard
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
