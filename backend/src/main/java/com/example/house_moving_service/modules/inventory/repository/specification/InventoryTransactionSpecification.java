package com.example.house_moving_service.modules.inventory.repository.specification;

import com.example.house_moving_service.modules.inventory.dto.request.InventoryTransactionFilterRequest;
import com.example.house_moving_service.modules.inventory.entity.InventoryTransaction;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InventoryTransactionSpecification {

    public static Specification<InventoryTransaction> filter(InventoryTransactionFilterRequest filter) {
        return (root, query, cb) -> {
            // Fetch hàng kho, đơn khi không phải count query để map response không bị N+1. Không fetch createdBy:
            // tên người thao tác lấy riêng theo createdById
            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("item", JoinType.INNER);
                root.fetch("booking", JoinType.LEFT);
            }
            if (filter == null) {
                return cb.conjunction();
            }

            List<Predicate> predicates = new ArrayList<>();
            if (filter.getItemId() != null) {
                predicates.add(cb.equal(root.get("item").get("id"), filter.getItemId()));
            }
            if (filter.getTxnType() != null) {
                predicates.add(cb.equal(root.get("txnType"), filter.getTxnType()));
            }
            if (filter.getBookingId() != null) {
                predicates.add(cb.equal(root.get("booking").get("id"), filter.getBookingId()));
            }
            if (filter.getSlipId() != null) {
                predicates.add(cb.equal(root.get("slip").get("id"), filter.getSlipId()));
            }
            // Khoảng ngày tạo, tính cả ngày cuối
            if (filter.getFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.getFrom().atStartOfDay()));
            }
            if (filter.getTo() != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), filter.getTo().plusDays(1).atStartOfDay()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
