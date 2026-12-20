package com.example.house_moving_service.modules.scheduling.service.impl;

import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;
import com.example.house_moving_service.modules.quotation.dto.response.EffectiveQuotation;
import com.example.house_moving_service.modules.quotation.service.QuotationLookupService;
import com.example.house_moving_service.modules.scheduling.dto.response.TeamRequirementResponse;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleStaffAssignment;
import com.example.house_moving_service.modules.scheduling.entity.ScheduleVehicleAssignment;
import com.example.house_moving_service.modules.scheduling.entity.Vehicle;
import com.example.house_moving_service.modules.scheduling.entity.VehicleType;
import com.example.house_moving_service.modules.scheduling.enums.AssignmentStatus;
import com.example.house_moving_service.modules.scheduling.enums.StaffAssignmentRole;
import com.example.house_moving_service.modules.scheduling.repository.VehicleTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TeamRequirementEvaluatorTest {

    private static final int BOOKING_ID = 7;

    @Mock
    private QuotationLookupService quotationLookupService;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;

    private TeamRequirementEvaluator evaluator;
    private VehicleType small;
    private Vehicle truck;

    @BeforeEach
    void setUp() {
        evaluator = new TeamRequirementEvaluator(quotationLookupService, vehicleTypeRepository);
        small = VehicleType.builder().id(1).name("Xe 1 tấn").maxWorkers(3).build();
        truck = Vehicle.builder().id(10).licensePlate("51C-010").vehicleType(small).build();
        when(vehicleTypeRepository.findAllById(any())).thenReturn(List.of(small));
        // Báo giá: 1 xe loại 1 (dòng VEHICLE), 2 người; dòng LABOR không tính là xe
        when(quotationLookupService.findEffective(BOOKING_ID)).thenReturn(Optional.of(EffectiveQuotation.builder()
                .id(30).bookingId(BOOKING_ID).workers(2)
                .lines(List.of(
                        EffectiveQuotation.Line.builder().lineIndex(0).category(QuoteItemCategory.VEHICLE)
                                .vehicleTypeId(1).quantity(BigDecimal.ONE).build(),
                        EffectiveQuotation.Line.builder().lineIndex(1).category(QuoteItemCategory.LABOR)
                                .quantity(new BigDecimal("2")).build()))
                .build()));
    }

    private List<ScheduleVehicleAssignment> vehicles() {
        return List.of(ScheduleVehicleAssignment.builder().vehicle(truck).status(AssignmentStatus.ASSIGNED).build());
    }

    private static ScheduleStaffAssignment person(long id, StaffAssignmentRole role, Vehicle vehicle, boolean leader) {
        return ScheduleStaffAssignment.builder().staff(Staff.builder().id(id).fullName("NV " + id).build())
                .role(role).vehicle(vehicle).leader(leader).status(AssignmentStatus.ASSIGNED).build();
    }

    @Test
    @DisplayName("Đủ xe theo loại, mỗi xe có tài xế, đủ người, đúng 1 Leader → complete")
    void complete() {
        TeamRequirementResponse res = evaluator.evaluate(BOOKING_ID, vehicles(), List.of(
                person(1, StaffAssignmentRole.DRIVER, truck, true),
                person(2, StaffAssignmentRole.LOADER, null, false)));

        assertTrue(res.complete());
        assertEquals(30, res.quotationId());
        assertEquals(2, res.requiredWorkers());
        assertEquals(1, res.vehicles().get(0).required());
        assertEquals(1, res.vehicles().get(0).assigned());
        assertTrue(res.missing().isEmpty());
    }

    @Test
    @DisplayName("Chưa xếp gì → thiếu xe, thiếu người, chưa có Leader")
    void empty() {
        TeamRequirementResponse res = evaluator.evaluate(BOOKING_ID, List.of(), List.of());

        assertFalse(res.complete());
        assertEquals(3, res.missing().size());
    }

    @Test
    @DisplayName("Xe chưa có tài xế, dòng người đã hủy không tính")
    void noDriver() {
        ScheduleStaffAssignment cancelledDriver = person(1, StaffAssignmentRole.DRIVER, truck, true);
        cancelledDriver.setStatus(AssignmentStatus.CANCELLED);

        TeamRequirementResponse res = evaluator.evaluate(BOOKING_ID, vehicles(), List.of(cancelledDriver,
                person(2, StaffAssignmentRole.LOADER, null, true), person(3, StaffAssignmentRole.LOADER, null, false)));

        assertFalse(res.complete());
        assertEquals(1, res.missing().size());
        assertTrue(res.missing().get(0).contains("chưa có tài xế"));
    }

    @Test
    @DisplayName("Chưa có báo giá chấp nhận → không đủ")
    void noQuote() {
        when(quotationLookupService.findEffective(BOOKING_ID)).thenReturn(Optional.empty());

        TeamRequirementResponse res = evaluator.evaluate(BOOKING_ID, vehicles(), List.of());

        assertFalse(res.complete());
        assertFalse(evaluator.hasAcceptedQuote(BOOKING_ID));
    }

    @Test
    @DisplayName("Chỉ thuê xe, workers = 0: đội chỉ có tài xế (làm Leader) → complete")
    void truckOnlyNoWorkers() {
        when(quotationLookupService.findEffective(BOOKING_ID)).thenReturn(Optional.of(EffectiveQuotation.builder()
                .id(31).bookingId(BOOKING_ID).workers(0)
                .lines(List.of(EffectiveQuotation.Line.builder().lineIndex(0).category(QuoteItemCategory.VEHICLE)
                        .vehicleTypeId(1).quantity(BigDecimal.ONE).build()))
                .build()));

        TeamRequirementResponse res = evaluator.evaluate(BOOKING_ID, vehicles(),
                List.of(person(1, StaffAssignmentRole.DRIVER, truck, true)));

        assertTrue(res.complete(), () -> String.join("; ", res.missing()));
        assertEquals(1, res.requiredWorkers());
    }

    @Test
    @DisplayName("Đội thừa người so với max(workers, số xe) → không đủ")
    void tooManyPeople() {
        TeamRequirementResponse res = evaluator.evaluate(BOOKING_ID, vehicles(), List.of(
                person(1, StaffAssignmentRole.DRIVER, truck, true),
                person(2, StaffAssignmentRole.LOADER, null, false),
                person(3, StaffAssignmentRole.LOADER, null, false)));

        assertFalse(res.complete());
        assertTrue(res.missing().get(0).contains("Cần 2 người"));
    }

    @Test
    @DisplayName("requiredPeople = max(workers, số xe); workers null coi như 0")
    void requiredPeople() {
        assertEquals(1, TeamRequirementEvaluator.requiredPeople(0, java.util.Map.of(1, 1)));
        assertEquals(1, TeamRequirementEvaluator.requiredPeople(null, java.util.Map.of(1, 1)));
        assertEquals(3, TeamRequirementEvaluator.requiredPeople(3, java.util.Map.of(1, 1)));
        assertEquals(2, TeamRequirementEvaluator.requiredPeople(1, java.util.Map.of(1, 1, 2, 1)));
    }
}
