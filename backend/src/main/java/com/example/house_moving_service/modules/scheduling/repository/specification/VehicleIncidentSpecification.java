package com.example.house_moving_service.modules.scheduling.repository.specification;

import com.example.house_moving_service.modules.scheduling.dto.request.VehicleIncidentFilterRequest;
import com.example.house_moving_service.modules.scheduling.entity.VehicleIncident;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VehicleIncidentSpecification {

    public static Specification<VehicleIncident> filter(VehicleIncidentFilterRequest filter) {
        return (root, query, cb) -> {
            // Fetch chuyến, xe, xe thay, tài xế thay khi không phải count query (tránh N+1 khi map response)
            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("movingSchedule", JoinType.INNER);
                root.fetch("vehicle", JoinType.INNER);
                root.fetch("replacementVehicle", JoinType.LEFT);
                root.fetch("replacementDriver", JoinType.LEFT);
            }
            if (filter == null) {
                return cb.conjunction();
            }

            List<Predicate> predicates = new ArrayList<>();
            if (filter.getStatus() != null) {
                predicates.add(cb.equal(root.get("status"), filter.getStatus()));
            }
            if (filter.getKind() != null) {
                predicates.add(cb.equal(root.get("kind"), filter.getKind()));
            }
            if (filter.getVehicleId() != null) {
                predicates.add(cb.equal(root.get("vehicle").get("id"), filter.getVehicleId()));
            }
            if (filter.getScheduleId() != null) {
                predicates.add(cb.equal(root.get("movingSchedule").get("id"), filter.getScheduleId()));
            }
            // Lọc theo ngày báo: [from 00:00, to + 1 ngày 00:00)
            if (filter.getFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("reportedAt"), filter.getFrom().atStartOfDay()));
            }
            if (filter.getTo() != null) {
                predicates.add(cb.lessThan(root.get("reportedAt"), filter.getTo().plusDays(1).atStartOfDay()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
