package com.example.house_moving_service.modules.catalog.dto;

import com.example.house_moving_service.modules.catalog.dto.request.CreateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.CreateServiceTypeRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceActiveRequest;
import com.example.house_moving_service.modules.catalog.dto.request.UpdateServiceTypeRequest;
import com.example.house_moving_service.modules.catalog.enums.ServiceTypeCode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceDtoValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    @DisplayName("CreateServiceTypeRequest: Hợp lệ khi đủ trường chuẩn")
    void testCreateServiceTypeRequest_valid() {
        CreateServiceTypeRequest req = CreateServiceTypeRequest.builder()
                .code(ServiceTypeCode.LABOR)
                .name("Cước xe tải")
                .description("Vận chuyển xe tải")
                .isActive(true)
                .build();

        Set<ConstraintViolation<CreateServiceTypeRequest>> violations = validator.validate(req);
        assertTrue(violations.isEmpty());
    }

    @Test
    @DisplayName("CreateServiceTypeRequest: Bắt lỗi khi thiếu code")
    void testCreateServiceTypeRequest_missingCode() {
        CreateServiceTypeRequest req = CreateServiceTypeRequest.builder().name("Nhóm mới").build();
        assertTrue(validator.validate(req).stream().anyMatch(v -> v.getPropertyPath().toString().equals("code")));
    }

    @Test
    @DisplayName("CreateServiceTypeRequest: Bắt lỗi khi name rỗng hoặc vượt quá 255 ký tự")
    void testCreateServiceTypeRequest_invalidName() {
        // Name rỗng
        CreateServiceTypeRequest blankReq = CreateServiceTypeRequest.builder()
                .name("   ")
                .build();
        Set<ConstraintViolation<CreateServiceTypeRequest>> violations = validator.validate(blankReq);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("name")));

        // Name vượt quá 255 ký tự
        CreateServiceTypeRequest longNameReq = CreateServiceTypeRequest.builder()
                .name("A".repeat(256))
                .build();
        violations = validator.validate(longNameReq);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getMessage().contains("tối đa 255 ký tự")
                || v.getMessage().contains("không được vượt quá 255 ký tự")));
    }

    @Test
    @DisplayName("UpdateServiceTypeRequest: Bắt lỗi khi isActive null hoặc name rỗng")
    void testUpdateServiceTypeRequest_invalid() {
        UpdateServiceTypeRequest req = UpdateServiceTypeRequest.builder()
                .name("")
                .isActive(null)
                .build();

        Set<ConstraintViolation<UpdateServiceTypeRequest>> violations = validator.validate(req);
        assertEquals(2, violations.size());
    }

    @Test
    @DisplayName("CreateServiceRequest: Bắt lỗi khi thiếu serviceTypeId, name, unit hoặc basePrice")
    void testCreateServiceRequest_missingRequiredFields() {
        CreateServiceRequest req = CreateServiceRequest.builder().build();

        Set<ConstraintViolation<CreateServiceRequest>> violations = validator.validate(req);
        assertFalse(violations.isEmpty());

        Set<String> violatedFields = violations.stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());

        assertTrue(violatedFields.contains("serviceTypeId"));
        assertTrue(violatedFields.contains("name"));
        assertTrue(violatedFields.contains("unit"));
        assertTrue(violatedFields.contains("basePrice"));
    }

    @Test
    @DisplayName("CreateServiceRequest: Bắt lỗi giá tiền bằng 0, số âm hoặc sai chữ số thập phân")
    void testCreateServiceRequest_invalidPrice() {
        // Giá bằng 0
        CreateServiceRequest zeroPriceReq = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ test")
                .unit("lần")
                .basePrice(BigDecimal.ZERO)
                .build();
        Set<ConstraintViolation<CreateServiceRequest>> violations = validator.validate(zeroPriceReq);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("basePrice")));

        // Giá âm
        CreateServiceRequest negativePriceReq = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ test")
                .unit("lần")
                .basePrice(new BigDecimal("-50000.00"))
                .build();
        violations = validator.validate(negativePriceReq);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("basePrice")));

        // Quá 2 chữ số thập phân
        CreateServiceRequest fractionReq = CreateServiceRequest.builder()
                .serviceTypeId(1)
                .name("Dịch vụ test")
                .unit("lần")
                .basePrice(new BigDecimal("10000.123"))
                .build();
        violations = validator.validate(fractionReq);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("basePrice")));
    }

    @Test
    @DisplayName("UpdateServiceRequest: Hợp lệ với dữ liệu chuẩn")
    void testUpdateServiceRequest_valid() {
        UpdateServiceRequest req = UpdateServiceRequest.builder()
                .serviceTypeId(2)
                .name("Bốc xếp tầng lầu")
                .description("Có hỗ trợ thang bộ")
                .unit("lần")
                .basePrice(new BigDecimal("250000.00"))
                .build();

        Set<ConstraintViolation<UpdateServiceRequest>> violations = validator.validate(req);
        assertTrue(violations.isEmpty());
    }

    @Test
    @DisplayName("CreateServiceRequest: Bắt lỗi unit rỗng hoặc quá 50 ký tự")
    void testCreateServiceRequest_invalidUnit() {
        CreateServiceRequest blankUnit = CreateServiceRequest.builder()
                .serviceTypeId(1).name("Dịch vụ test").unit("  ").basePrice(new BigDecimal("10000.00")).build();
        assertTrue(validator.validate(blankUnit).stream().anyMatch(v -> v.getPropertyPath().toString().equals("unit")));

        CreateServiceRequest longUnit = CreateServiceRequest.builder()
                .serviceTypeId(1).name("Dịch vụ test").unit("x".repeat(51)).basePrice(new BigDecimal("10000.00")).build();
        assertTrue(validator.validate(longUnit).stream().anyMatch(v -> v.getPropertyPath().toString().equals("unit")));
    }

    @Test
    @DisplayName("UpdateServiceActiveRequest: Hợp lệ với true / false, bắt lỗi khi thiếu isActive")
    void testUpdateServiceActiveRequest() {
        assertTrue(validator.validate(UpdateServiceActiveRequest.builder().isActive(true).build()).isEmpty());
        assertTrue(validator.validate(UpdateServiceActiveRequest.builder().isActive(false).build()).isEmpty());

        Set<ConstraintViolation<UpdateServiceActiveRequest>> violations =
                validator.validate(UpdateServiceActiveRequest.builder().build());
        assertEquals(1, violations.size());
        assertEquals("isActive", violations.iterator().next().getPropertyPath().toString());
    }
}
