package com.example.house_moving_service.modules.inventory.repository.specification;

import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipFilterRequest;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MaterialSlipSpecification {

    public static Specification<MaterialSlip> filter(MaterialSlipFilterRequest filter) {
        return (root, query, cb) -> {
            // Fetch đơn khi không phải count query để lấy mã đơn không bị N+1
            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("booking", JoinType.INNER);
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
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
