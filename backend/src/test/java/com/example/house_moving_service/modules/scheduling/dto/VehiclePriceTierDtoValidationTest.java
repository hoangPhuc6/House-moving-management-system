package com.example.house_moving_service.modules.scheduling.dto;

import com.example.house_moving_service.modules.scheduling.dto.request.ReplaceVehiclePriceTiersRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.VehiclePriceTierItemRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VehiclePriceTierDtoValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private static VehiclePriceTierItemRequest tier(String fromKm, String toKm, String price) {
        return VehiclePriceTierItemRequest.builder()
                .fromKm(fromKm == null ? null : new BigDecimal(fromKm))
                .toKm(toKm == null ? null : new BigDecimal(toKm))
                .pricePerKm(price == null ? null : new BigDecimal(price))
                .build();
    }

    private static Set<String> fields(ReplaceVehiclePriceTiersRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString)
                .collect(Collectors.toSet());
    }

    @Test
    @DisplayName("Hợp lệ khi đủ trường; bậc cuối để trống toKm")
    void valid() {
        assertTrue(fields(ReplaceVehiclePriceTiersRequest.builder()
                .tiers(List.of(tier("0", "10", "30000"), tier("10", null, "20000"))).build()).isEmpty());
    }

    @Test
    @DisplayName("Quy tắc: đơn giá mỗi km phải > 0 (bằng 0 hoặc âm đều lỗi)")
    void rule_pricePerKmPositive() {
        assertEquals(Set.of("tiers[0].pricePerKm", "tiers[1].pricePerKm"), fields(ReplaceVehiclePriceTiersRequest.builder()
                .tiers(List.of(tier("0", "10", "0"), tier("10", null, "-5000"))).build()));
    }

    @Test
    @DisplayName("Thiếu fromKm, thiếu đơn giá, fromKm âm → lỗi đúng trường")
    void missingOrNegativeFields() {
        assertEquals(Set.of("tiers[0].fromKm", "tiers[0].pricePerKm", "tiers[1].fromKm"),
                fields(ReplaceVehiclePriceTiersRequest.builder()
                        .tiers(List.of(tier(null, "10", null), tier("-1", null, "20000"))).build()));
    }

    @Test
    @DisplayName("Danh sách bậc rỗng, thiếu, hoặc có phần tử null → lỗi")
    void emptyOrNullTiers() {
        assertEquals(Set.of("tiers"), fields(ReplaceVehiclePriceTiersRequest.builder().tiers(List.of()).build()));
        assertEquals(Set.of("tiers"), fields(ReplaceVehiclePriceTiersRequest.builder().build()));

        List<VehiclePriceTierItemRequest> withNull = new ArrayList<>();
        withNull.add(null);
        assertEquals(Set.of("tiers[0].<list element>"),
                fields(ReplaceVehiclePriceTiersRequest.builder().tiers(withNull).build()));
    }
}
