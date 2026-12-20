package com.example.house_moving_service.common.dto;

import com.example.house_moving_service.modules.booking.dto.request.BookingLocationRequest;
import com.example.house_moving_service.modules.booking.dto.request.BookingVehicleRequest;
import com.example.house_moving_service.modules.booking.dto.request.CreateBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.ManagementCancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.RequestedServiceRequest;
import com.example.house_moving_service.modules.catalog.dto.request.CreateServiceTypeRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.AssignStaffRequest;
import com.example.house_moving_service.modules.scheduling.dto.request.CreateVehicleTypeRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** JSON thiếu trường không bắt buộc → DTO giữ giá trị mặc định, không lỗi và không thành null. */
class RequestDtoDefaultsTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    @DisplayName("Xếp đội không gửi leader → false")
    void assignStaff() {
        AssignStaffRequest request = mapper.readValue(
                "{\"assignments\":[{\"userId\":5,\"role\":\"LOADER\"},{\"userId\":2,\"role\":\"DRIVER\",\"leader\":true}]}",
                AssignStaffRequest.class);
        assertThat(request.getAssignments()).extracting(AssignStaffRequest.Item::isLeader).containsExactly(false, true);
        assertThat(request.getAssignments().get(0).getUserId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("Đặt đơn không gửi floor, quantity, services, vehicles → 0, 1, danh sách rỗng")
    void booking() {
        assertThat(mapper.readValue("{\"province\":\"TP.HCM\"}", BookingLocationRequest.class).getFloor()).isZero();
        assertThat(mapper.readValue("{\"vehicleTypeId\":1}", BookingVehicleRequest.class).getQuantity()).isEqualTo(1);
        assertThat(mapper.readValue("{\"serviceId\":1}", RequestedServiceRequest.class).getQuantity()).isEqualTo(1);
        CreateBookingRequest booking = mapper.readValue("{\"contactName\":\"A\"}", CreateBookingRequest.class);
        assertThat(booking.getServices()).isEmpty();
        assertThat(booking.getVehicles()).isEmpty();
    }

    @Test
    @DisplayName("Hủy đơn không gửi cause, tạo danh mục không gửi isActive → giữ mặc định")
    void otherDefaults() {
        assertThat(mapper.readValue("{\"reason\":\"x\"}", ManagementCancelBookingRequest.class).getCause())
                .isEqualTo(ManagementCancelBookingRequest.builder().build().getCause()).isNotNull();
        assertThat(mapper.readValue("{\"name\":\"x\"}", CreateServiceTypeRequest.class).getIsActive()).isTrue();
        assertThat(mapper.readValue("{\"name\":\"x\"}", CreateVehicleTypeRequest.class).getIsActive()).isTrue();
    }
}
