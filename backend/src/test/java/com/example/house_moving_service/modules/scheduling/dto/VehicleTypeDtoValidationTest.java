package com.example.house_moving_service.modules.scheduling.dto;

import com.example.house_moving_service.modules.scheduling.dto.request.CreateVehicleTypeRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.UpdateVehicleTypeRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VehicleTypeDtoValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private static CreateVehicleTypeRequest.CreateVehicleTypeRequestBuilder validCreate() {
        return CreateVehicleTypeRequest.builder()
                .name("Xe tải 2 tấn")
                .capacityTons(new BigDecimal("2.00"))
                .minFare(new BigDecimal("150000.00"))
                .outOfAreaPricePerKm(new BigDecimal("7000.00"))
                .maxWorkers(4);
    }

    private static <T> Set<String> fields(Set<ConstraintViolation<T>> violations) {
        return violations.stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    @Test
    @DisplayName("CreateVehicleTypeRequest: hợp lệ khi đủ trường; giá bằng 0 vẫn hợp lệ")
    void create_valid() {
        assertTrue(validator.validate(validCreate().build()).isEmpty());
        assertTrue(validator.validate(validCreate()
                .minFare(BigDecimal.ZERO).outOfAreaPricePerKm(BigDecimal.ZERO).build()).isEmpty());
    }

    @Test
    @DisplayName("CreateVehicleTypeRequest: thiếu tải trọng, giá tối thiểu, giá ngoài bán kính, số người → lỗi từng trường")
    void create_missingFields() {
        Set<String> violated = fields(validator.validate(CreateVehicleTypeRequest.builder().name("Xe tải").build()));

        assertEquals(Set.of("capacityTons", "minFare", "outOfAreaPricePerKm", "maxWorkers"), violated);
    }

    @Test
    @DisplayName("CreateVehicleTypeRequest: minFare < 0 → lỗi")
    void create_negativeMinFare() {
        assertEquals(Set.of("minFare"),
                fields(validator.validate(validCreate().minFare(new BigDecimal("-1")).build())));
    }

    @Test
    @DisplayName("CreateVehicleTypeRequest: outOfAreaPricePerKm < 0 → lỗi")
    void create_negativeOutOfAreaPrice() {
        assertEquals(Set.of("outOfAreaPricePerKm"),
                fields(validator.validate(validCreate().outOfAreaPricePerKm(new BigDecimal("-0.01")).build())));
    }

    @Test
    @DisplayName("CreateVehicleTypeRequest: maxWorkers < 1 → lỗi")
    void create_maxWorkersBelowOne() {
        assertEquals(Set.of("maxWorkers"), fields(validator.validate(validCreate().maxWorkers(0).build())));
    }

    @Test
    @DisplayName("CreateVehicleTypeRequest: capacityTons = 0 hoặc âm, hoặc quá 3 chữ số phần nguyên → lỗi")
    void create_invalidCapacity() {
        assertEquals(Set.of("capacityTons"),
                fields(validator.validate(validCreate().capacityTons(BigDecimal.ZERO).build())));
        assertEquals(Set.of("capacityTons"),
                fields(validator.validate(validCreate().capacityTons(new BigDecimal("-2")).build())));
        assertEquals(Set.of("capacityTons"),
                fields(validator.validate(validCreate().capacityTons(new BigDecimal("1000.00")).build())));
    }

    @Test
    @DisplayName("UpdateVehicleTypeRequest: cùng quy tắc với khi tạo")
    void update_rules() {
        UpdateVehicleTypeRequest invalid = UpdateVehicleTypeRequest.builder()
                .name("Xe tải 2 tấn")
                .capacityTons(BigDecimal.ZERO)
                .minFare(new BigDecimal("-1"))
                .outOfAreaPricePerKm(new BigDecimal("-1"))
                .maxWorkers(0)
                .build();

        assertEquals(Set.of("capacityTons", "minFare", "outOfAreaPricePerKm", "maxWorkers"),
                fields(validator.validate(invalid)));
    }
}
