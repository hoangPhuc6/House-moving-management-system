package com.example.house_moving_service.modules.booking.controller.management;

import com.example.house_moving_service.modules.booking.dto.request.BookingManagementFilterRequest;
import com.example.house_moving_service.modules.booking.dto.request.ManagementCancelBookingRequest;
import com.example.house_moving_service.modules.booking.enums.CancelCause;
import com.example.house_moving_service.modules.booking.dto.request.ReviewBookingRequest;
import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingDetailResponse;
import com.example.house_moving_service.modules.booking.dto.response.BookingSummaryResponse;
import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.security.userdetails.CustomUserDetails;
import com.example.house_moving_service.modules.booking.service.BookingManagementService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ManagementBookingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private BookingManagementService bookingManagementService;

    private CustomUserDetails createMockUserDetails(Long id, String email, RoleCode roleCode) {
        Role role = Role.builder()
                .id(1L)
                .code(roleCode)
                .name(roleCode.name())
                .build();

        User user = User.builder()
                .id(id)
                .email(email)
                .password("encoded_pass")
                .isActive(true)
                .roles(Set.of(role))
                .build();

        return new CustomUserDetails(user);
    }

    private BookingSummaryResponse createMockSummary(Integer id, String code, BookingStatus status) {
        return BookingSummaryResponse.builder()
                .id(id)
                .bookingCode(code)
                .status(status)
                .finalAmount(new BigDecimal("2000000.00"))
                .pickupAddress("123 Lê Lợi, Q1, TP.HCM")
                .dropoffAddress("456 Nguyễn Thị Minh Khai, Q3, TP.HCM")
                .desiredStartAt(LocalDateTime.now().plusDays(2))
                .createdAt(LocalDateTime.now())
                .build();
    }

    private BookingDetailResponse createMockDetail(Integer id, String code, BookingStatus status) {
        return BookingDetailResponse.builder()
                .id(id)
                .bookingCode(code)
                .customerId(99L)
                .customerName("Khách Hàng Mẫu")
                .contactName("Khách Hàng Mẫu")
                .contactPhone("0987654321")
                .status(status)
                .finalAmount(new BigDecimal("2000000.00"))
                .note("Ghi chú khảo sát nội bộ")
                .desiredStartAt(LocalDateTime.now().plusDays(2))
                .createdAt(LocalDateTime.now())
                .build();
    }

    // =========================================================================
    // 1. GET /api/v1/management/bookings (Tìm kiếm & phân trang)
    // =========================================================================

    @Test
    @DisplayName("GET /api/v1/management/bookings - Admin truy cập thành công -> Trả về 200 OK")
    void searchBookings_AdminRole_Returns200() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);
        BookingSummaryResponse summary = createMockSummary(1, "BKG2610190001", BookingStatus.NEW_PENDING_SURVEY);
        PageResponse<BookingSummaryResponse> pageResponse = PageResponse.<BookingSummaryResponse>builder()
                .pageNo(1)
                .pageSize(10)
                .totalPages(1)
                .totalElements(1)
                .last(true)
                .items(List.of(summary))
                .build();

        when(bookingManagementService.searchAllBookings(any(BookingManagementFilterRequest.class), any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(get("/api/v1/management/bookings")
                        .with(user(admin))
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.items[0].bookingCode").value("BKG2610190001"))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    @DisplayName("GET /api/v1/management/bookings - Dispatcher truy cập thành công -> Trả về 200 OK")
    void searchBookings_DispatcherRole_Returns200() throws Exception {
        CustomUserDetails dispatcher = createMockUserDetails(2L, "dispatcher@example.com", RoleCode.COORDINATOR);
        BookingSummaryResponse summary = createMockSummary(2, "BKG2610190002", BookingStatus.QUOTED_PENDING_SCHEDULE);
        PageResponse<BookingSummaryResponse> pageResponse = PageResponse.<BookingSummaryResponse>builder()
                .pageNo(1)
                .pageSize(10)
                .totalPages(1)
                .totalElements(1)
                .last(true)
                .items(List.of(summary))
                .build();

        when(bookingManagementService.searchAllBookings(any(BookingManagementFilterRequest.class), any(Pageable.class)))
                .thenReturn(pageResponse);

        mockMvc.perform(get("/api/v1/management/bookings")
                        .with(user(dispatcher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.items[0].bookingCode").value("BKG2610190002"));
    }

    @Test
    @DisplayName("GET /api/v1/management/bookings - Lọc với tham số status & bookingCode -> Trả về 200 OK")
    void searchBookings_WithFilters_Returns200() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);
        PageResponse<BookingSummaryResponse> emptyPage = PageResponse.<BookingSummaryResponse>builder()
                .pageNo(1)
                .pageSize(10)
                .totalPages(0)
                .totalElements(0)
                .last(true)
                .items(List.of())
                .build();

        when(bookingManagementService.searchAllBookings(any(BookingManagementFilterRequest.class), any(Pageable.class)))
                .thenReturn(emptyPage);

        mockMvc.perform(get("/api/v1/management/bookings")
                        .with(user(admin))
                        .param("status", "QUOTED_PENDING_SCHEDULE")
                        .param("bookingCode", "BKG261019"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    @DisplayName("GET /api/v1/management/bookings - Role CUSTOMER gọi API quản trị -> Bị chặn 403 Forbidden")
    void searchBookings_CustomerForbidden_Returns403() throws Exception {
        CustomUserDetails customer = createMockUserDetails(10L, "customer@example.com", RoleCode.CUSTOMER);

        mockMvc.perform(get("/api/v1/management/bookings")
                        .with(user(customer)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_FORBIDDEN.getCode()));
    }

    @Test
    @DisplayName("GET /api/v1/management/bookings - Không có token -> Trả về 401 Unauthorized")
    void searchBookings_Unauthorized_Returns401() throws Exception {
        mockMvc.perform(get("/api/v1/management/bookings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_UNAUTHORIZED.getCode()));
    }

    // =========================================================================
    // 2. GET /api/v1/management/bookings/{id} (Chi tiết đơn hàng)
    // =========================================================================

    @Test
    @DisplayName("GET /api/v1/management/bookings/{id} - Admin xem chi tiết đơn bất kỳ -> Trả về 200 OK")
    void getBookingDetail_AdminCanViewAnyBooking_Returns200() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);
        BookingDetailResponse detail = createMockDetail(100, "BKG100", BookingStatus.NEW_PENDING_SURVEY);

        when(bookingManagementService.getBookingDetailByManagement(100)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/management/bookings/100")
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.id").value(100))
                .andExpect(jsonPath("$.data.bookingCode").value("BKG100"));
    }

    @Test
    @DisplayName("GET /api/v1/management/bookings/{id} - Dispatcher xem chi tiết đơn -> Trả về 200 OK")
    void getBookingDetail_DispatcherCanViewAnyBooking_Returns200() throws Exception {
        CustomUserDetails dispatcher = createMockUserDetails(2L, "dispatcher@example.com", RoleCode.COORDINATOR);
        BookingDetailResponse detail = createMockDetail(100, "BKG100", BookingStatus.NEW_PENDING_SURVEY);

        when(bookingManagementService.getBookingDetailByManagement(100)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/management/bookings/100")
                        .with(user(dispatcher)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.id").value(100));
    }

    @Test
    @DisplayName("GET /api/v1/management/bookings/{id} - Không tìm thấy đơn hàng -> Trả về 404 Not Found")
    void getBookingDetail_NotFound_Returns404() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);

        when(bookingManagementService.getBookingDetailByManagement(999))
                .thenThrow(new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, 999));

        mockMvc.perform(get("/api/v1/management/bookings/999")
                        .with(user(admin)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_BOOKING_NOT_FOUND.getCode()));
    }

    // =========================================================================
    // 3. PATCH /api/v1/management/bookings/{id}/cancel (Hủy đơn hàng quản trị)
    // =========================================================================

    @Test
    @DisplayName("PATCH /api/v1/management/bookings/{id}/cancel - Admin hủy đơn CONFIRMED -> Trả về 200 OK")
    void cancelBooking_ManagementCancelConfirmedOrder_Returns200() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);
        ManagementCancelBookingRequest request = ManagementCancelBookingRequest.builder()
                .reason("Khách hàng báo hủy gấp do thay đổi ngày nhận nhà")
                .build();

        BookingDetailResponse detail = createMockDetail(100, "BKG100", BookingStatus.CANCELLED);

        when(bookingManagementService.cancelBookingByManagement(eq(100), any(ManagementCancelBookingRequest.class), eq(1L)))
                .thenReturn(detail);

        mockMvc.perform(patch("/api/v1/management/bookings/100/cancel")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.message").value("Hủy đơn hàng thành công"))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    @DisplayName("PATCH /api/v1/management/bookings/{id}/cancel - Đơn đã bị CANCELLED từ trước -> Trả về 400 Bad Request")
    void cancelBooking_AlreadyCancelled_Returns400() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);
        ManagementCancelBookingRequest request = ManagementCancelBookingRequest.builder()
                .reason("Hủy đơn đã bị hủy")
                .build();

        when(bookingManagementService.cancelBookingByManagement(eq(100), any(ManagementCancelBookingRequest.class), eq(1L)))
                .thenThrow(new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS));

        mockMvc.perform(patch("/api/v1/management/bookings/100/cancel")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_BOOKING_INVALID_STATUS.getCode()));
    }

    @Test
    @DisplayName("PATCH /{id}/cancel - Gửi nguyên nhân COMPANY -> service nhận đúng nguyên nhân")
    void cancelBooking_WithCause_PassesCause() throws Exception {
        CustomUserDetails dispatcher = createMockUserDetails(2L, "dispatcher@example.com", RoleCode.COORDINATOR);
        when(bookingManagementService.cancelBookingByManagement(eq(100), any(ManagementCancelBookingRequest.class), eq(2L)))
                .thenReturn(createMockDetail(100, "BKG100", BookingStatus.CANCELLED));

        mockMvc.perform(patch("/api/v1/management/bookings/100/cancel")
                        .with(user(dispatcher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"Xe hỏng\", \"cause\": \"COMPANY\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<ManagementCancelBookingRequest> captor = ArgumentCaptor.forClass(ManagementCancelBookingRequest.class);
        verify(bookingManagementService).cancelBookingByManagement(eq(100), captor.capture(), eq(2L));
        assertThat(captor.getValue().getCause()).isEqualTo(CancelCause.COMPANY);
        assertThat(captor.getValue().getReason()).isEqualTo("Xe hỏng");
    }

    @Test
    @DisplayName("PATCH /{id}/cancel - Thiếu lý do -> 400 mã 1001")
    void cancelBooking_MissingReason_Returns400() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);

        mockMvc.perform(patch("/api/v1/management/bookings/100/cancel")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cause\": \"COMPANY\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
        verify(bookingManagementService, never()).cancelBookingByManagement(any(), any(), any());
    }

    @Test
    @DisplayName("PATCH /{id}/cancel - Khách gọi API hủy phía quản lý -> 403")
    void cancelBooking_Customer_Returns403() throws Exception {
        CustomUserDetails customer = createMockUserDetails(10L, "customer@example.com", RoleCode.CUSTOMER);

        mockMvc.perform(patch("/api/v1/management/bookings/100/cancel")
                        .with(user(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"Hủy\"}"))
                .andExpect(status().isForbidden());
    }

    // =========================================================================
    // PATCH /api/v1/management/bookings/{id}/review (Duyệt đơn thuê xe)
    // =========================================================================

    @Test
    @DisplayName("PATCH /{id}/review - Điều phối duyệt đơn thuê xe -> 200, trạng thái SURVEYED_PENDING_CONFIRM")
    void reviewBooking_DispatcherApproves_Returns200() throws Exception {
        CustomUserDetails dispatcher = createMockUserDetails(2L, "dispatcher@example.com", RoleCode.COORDINATOR);
        when(bookingManagementService.reviewTruckOnlyBooking(eq(200), any(ReviewBookingRequest.class), eq(2L)))
                .thenReturn(createMockDetail(200, "BK-TRUCK-200", BookingStatus.SURVEYED_PENDING_CONFIRM));

        mockMvc.perform(patch("/api/v1/management/bookings/200/review")
                        .with(user(dispatcher))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"APPROVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đã ghi nhận quyết định duyệt đơn"))
                .andExpect(jsonPath("$.data.status").value("SURVEYED_PENDING_CONFIRM"));
    }

    @Test
    @DisplayName("PATCH /{id}/review - Thiếu decision -> 400 mã 1001")
    void reviewBooking_MissingDecision_Returns400() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);

        mockMvc.perform(patch("/api/v1/management/bookings/200/review")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_INVALID_INPUT.getCode()))
                .andExpect(jsonPath("$.errors.decision").exists());
    }

    @Test
    @DisplayName("PATCH /{id}/review - Khách hàng gọi API duyệt -> 403")
    void reviewBooking_Customer_Returns403() throws Exception {
        CustomUserDetails customer = createMockUserDetails(10L, "customer@example.com", RoleCode.CUSTOMER);

        mockMvc.perform(patch("/api/v1/management/bookings/200/review")
                        .with(user(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"APPROVE\"}"))
                .andExpect(status().isForbidden());
        verify(bookingManagementService, never()).reviewTruckOnlyBooking(any(), any(), any());
    }

    @Test
    @DisplayName("PATCH /{id}/review - Đơn không ở PENDING_REVIEW -> 400 mã 4002")
    void reviewBooking_InvalidStatus_Returns400() throws Exception {
        CustomUserDetails admin = createMockUserDetails(1L, "admin@example.com", RoleCode.ADMIN);
        when(bookingManagementService.reviewTruckOnlyBooking(eq(200), any(ReviewBookingRequest.class), eq(1L)))
                .thenThrow(new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS));

        mockMvc.perform(patch("/api/v1/management/bookings/200/review")
                        .with(user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"REJECT\", \"reason\": \"Hết xe\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_BOOKING_INVALID_STATUS.getCode()));
    }
}
