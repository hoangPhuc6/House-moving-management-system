package com.example.house_moving_service.modules.inventory.repository.specification;

import com.example.house_moving_service.modules.inventory.dto.request.MaterialFilterRequest;
import com.example.house_moving_service.modules.inventory.entity.InventoryItem;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InventoryItemSpecification {

    public static Specification<InventoryItem> filter(MaterialFilterRequest filter) {
        return (root, query, cb) -> {
            // Fetch dịch vụ khi không phải count query để map tên / giá không bị N+1
            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("service", JoinType.LEFT);
            }
            if (filter == null) {
                return cb.conjunction();
            }

            List<Predicate> predicates = new ArrayList<>();

            if (filter.getKind() != null) {
                predicates.add(cb.equal(root.get("kind"), filter.getKind()));
            }
            if (filter.getIsActive() != null) {
                predicates.add(cb.equal(root.get("isActive"), filter.getIsActive()));
            }
            if (filter.getKeyword() != null && !filter.getKeyword().isBlank()) {
                String pattern = "%" + escapeLike(filter.getKeyword().trim().toUpperCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.upper(root.get("name")), pattern, '\\'));
            }
            if (filter.getLowStock() != null) {
                // Tồn thấp: stock < min_stock (so sánh hai cột của cùng dòng)
                predicates.add(Boolean.TRUE.equals(filter.getLowStock())
                        ? cb.lessThan(root.get("stock"), root.get("minStock"))
                        : cb.greaterThanOrEqualTo(root.get("stock"), root.get("minStock")));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // Người dùng gõ % hoặc _ thì tìm đúng ký tự đó, không coi là wildcard
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
