package com.example.house_moving_service.modules.booking.controller.client;

import com.example.house_moving_service.modules.booking.dto.request.BookingLocationRequest;
import com.example.house_moving_service.modules.booking.dto.request.CancelBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.CoordinateRequest;
import com.example.house_moving_service.modules.booking.dto.request.CreateBookingRequest;
import com.example.house_moving_service.modules.booking.dto.request.RequestedServiceRequest;
import com.example.house_moving_service.modules.booking.dto.request.RouteCheckRequest;
import com.example.house_moving_service.modules.booking.dto.request.SurveyPreferenceRequest;
import com.example.house_moving_service.modules.booking.dto.response.RouteCheckResponse;
import com.example.house_moving_service.modules.booking.enums.HouseType;
import com.example.house_moving_service.modules.booking.enums.ServiceMode;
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
import com.example.house_moving_service.modules.booking.service.BookingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BookingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @MockitoBean
    private BookingService bookingService;

    private CustomUserDetails createMockCustomerUserDetails(Long id, String email) {
        Role customerRole = Role.builder()
                .id(4L)
                .code(RoleCode.CUSTOMER)
                .name("CUSTOMER")
                .build();

        User user = User.builder()
                .id(id)
                .email(email)
                .password("encoded_pass")
                .isActive(true)
                .roles(Set.of(customerRole))
                .build();

        return new CustomUserDetails(user);
    }

    private CustomUserDetails createMockAdminUserDetails(Long id, String email) {
        Role adminRole = Role.builder()
                .id(1L)
                .code(RoleCode.ADMIN)
                .name("ADMIN")
                .build();

        User user = User.builder()
                .id(id)
                .email(email)
                .password("encoded_pass")
                .isActive(true)
                .roles(Set.of(adminRole))
                .build();

        return new CustomUserDetails(user);
    }

    private CreateBookingRequest createValidCreateRequest() {
        return CreateBookingRequest.builder()
                .serviceMode(ServiceMode.FULL_PACKAGE)
                .desiredStartAt(LocalDateTime.now().plusDays(1))
                .contactName("Nguyễn Văn A")
                .contactPhone("0987654321")
                .note("Dọn nhà cẩn thận, tránh va đập")
                .pickup(BookingLocationRequest.builder()
                        .province("TP. Hồ Chí Minh").ward("Phường Sài Gòn").street("123 Lê Lợi")
                        .address("123 Lê Lợi, Phường Sài Gòn, TP.HCM")
                        .lat(new BigDecimal("10.776889")).lng(new BigDecimal("106.700806"))
                        .houseType(HouseType.GROUND_FLOOR).floor(0)
                        .build())
                .dropoff(BookingLocationRequest.builder()
                        .province("TP. Hồ Chí Minh").ward("Phường Xuân Hòa").street("456 Nguyễn Thị Minh Khai")
                        .address("456 Nguyễn Thị Minh Khai, Phường Xuân Hòa, TP.HCM")
                        .lat(new BigDecimal("10.782622")).lng(new BigDecimal("106.695844"))
                        .houseType(HouseType.APARTMENT).floor(2)
                        .build())
                .services(List.of(RequestedServiceRequest.builder().serviceId(1).quantity(1).build()))
                .survey(SurveyPreferenceRequest.builder().method(SurveyPreferenceRequest.VIDEO_CALL).build())
                .build();
    }

    private BookingDetailResponse createMockDetailResponse(Integer id, Long customerId, String code, BookingStatus bookingStatus) {
        return BookingDetailResponse.builder()
                .id(id)
                .bookingCode(code)
                .customerId(customerId)
                .customerName("Nguyễn Văn A")
                .contactName("Nguyễn Văn A")
                .contactPhone("0987654321")
                .status(bookingStatus)
                .finalAmount(new BigDecimal("1500000.00"))
                .note("Dọn nhà cẩn thận")
                .desiredStartAt(LocalDateTime.now().plusDays(1))
                .createdAt(LocalDateTime.now())
                .build();
    }

    // =========================================================================
    // 1. POST /api/v1/bookings (Tạo mới đơn hàng)
    // =========================================================================

    @Test
    @DisplayName("POST /api/v1/bookings - Thành công với quyền CUSTOMER -> Trả về 201 Created")
    void createBooking_Success_Returns201Created() throws Exception {
        CreateBookingRequest request = createValidCreateRequest();
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");
        BookingDetailResponse response = createMockDetailResponse(1, 10L, "BKG2610190001", BookingStatus.NEW_PENDING_SURVEY);

        when(bookingService.createBooking(any(CreateBookingRequest.class), eq(10L))).thenReturn(response);

        mockMvc.perform(post("/api/v1/bookings")
                        .with(user(userDetails))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.message").value("Tạo đơn đặt chuyển nhà thành công"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.bookingCode").value("BKG2610190001"))
                .andExpect(jsonPath("$.data.status").value("NEW_PENDING_SURVEY"))
                .andExpect(jsonPath("$.data.finalAmount").value("1500000.00"));
    }

    @Test
    @DisplayName("POST /api/v1/bookings - Không có token -> Trả về 401 Unauthorized")
    void createBooking_Unauthorized_WhenNoToken_Returns401() throws Exception {
        CreateBookingRequest request = createValidCreateRequest();

        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("POST /api/v1/bookings - User có role ADMIN gọi API CUSTOMER -> Trả về 403 Forbidden")
    void createBooking_WrongRoleAdmin_Returns403Forbidden() throws Exception {
        CreateBookingRequest request = createValidCreateRequest();
        CustomUserDetails adminDetails = createMockAdminUserDetails(1L, "admin@example.com");

        mockMvc.perform(post("/api/v1/bookings")
                        .with(user(adminDetails))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_FORBIDDEN.getCode()));
    }

    @Test
    @DisplayName("POST /api/v1/bookings - Số điện thoại liên hệ sai định dạng -> Trả về 400 Bad Request")
    void createBooking_InvalidPhone_Returns400BadRequest() throws Exception {
        CreateBookingRequest request = createValidCreateRequest();
        request.setContactPhone("123456"); // Sai Regex số điện thoại VN

        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");

        mockMvc.perform(post("/api/v1/bookings")
                        .with(user(userDetails))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_INVALID_INPUT.getCode()))
                .andExpect(jsonPath("$.errors.contactPhone").exists());
    }

    @Test
    @DisplayName("POST /api/v1/bookings - Thiếu điểm đi -> Trả về 400 Bad Request")
    void createBooking_MissingPickup_Returns400BadRequest() throws Exception {
        CreateBookingRequest request = createValidCreateRequest();
        request.setPickup(null); // Vi phạm @NotNull

        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");

        mockMvc.perform(post("/api/v1/bookings")
                        .with(user(userDetails))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_INVALID_INPUT.getCode()))
                .andExpect(jsonPath("$.errors.pickup").exists());
    }

    @Test
    @DisplayName("POST /api/v1/bookings - Hình thức khảo sát không thuộc PHOTO / VIDEO_CALL / ON_SITE -> 400")
    void createBooking_InvalidSurveyMethod_Returns400BadRequest() throws Exception {
        CreateBookingRequest request = createValidCreateRequest();
        request.getSurvey().setMethod("ONSITE");

        mockMvc.perform(post("/api/v1/bookings")
                        .with(user(createMockCustomerUserDetails(10L, "customer@example.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_INVALID_INPUT.getCode()))
                .andExpect(jsonPath("$.errors['survey.method']").exists());
    }

    @Test
    @DisplayName("POST /api/v1/bookings - Không chọn dịch vụ nào vẫn hợp lệ -> 201")
    void createBooking_WithoutServices_Returns201() throws Exception {
        CreateBookingRequest request = createValidCreateRequest();
        request.setServices(List.of());
        when(bookingService.createBooking(any(CreateBookingRequest.class), eq(10L)))
                .thenReturn(createMockDetailResponse(1, 10L, "BKG2610190001", BookingStatus.NEW_PENDING_SURVEY));

        mockMvc.perform(post("/api/v1/bookings")
                        .with(user(createMockCustomerUserDetails(10L, "customer@example.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
    }

    // =========================================================================
    // POST /api/v1/bookings/route-check (Kiểm lộ trình trước khi đặt)
    // =========================================================================

    @Test
    @DisplayName("POST /api/v1/bookings/route-check - Trả km, cờ ngoài vùng, có được khảo sát tận nơi -> 200")
    void checkRoute_Success_Returns200() throws Exception {
        RouteCheckRequest request = RouteCheckRequest.builder()
                .pickup(CoordinateRequest.builder().lat(new BigDecimal("10.9")).lng(new BigDecimal("106.8")).build())
                .dropoff(CoordinateRequest.builder().lat(new BigDecimal("10.78")).lng(new BigDecimal("106.69")).build())
                .build();
        when(bookingService.checkRoute(any(RouteCheckRequest.class))).thenReturn(RouteCheckResponse.builder()
                .distanceKm(new BigDecimal("18.40")).depotToPickupKm(new BigDecimal("14.20"))
                .depotToDropoffKm(new BigDecimal("6.10")).outOfServiceArea(false)
                .serviceRadiusKm(new BigDecimal("20")).onSiteSurveyAllowed(false)
                .freeSurveyRadiusKm(new BigDecimal("10")).build());

        mockMvc.perform(post("/api/v1/bookings/route-check")
                        .with(user(createMockCustomerUserDetails(10L, "customer@example.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.depotToPickupKm").value(14.20))
                .andExpect(jsonPath("$.data.outOfServiceArea").value(false))
                .andExpect(jsonPath("$.data.onSiteSurveyAllowed").value(false))
                .andExpect(jsonPath("$.data.freeSurveyRadiusKm").value(10));
    }

    @Test
    @DisplayName("POST /api/v1/bookings/route-check - Thiếu tọa độ điểm đến -> 400")
    void checkRoute_MissingDropoff_Returns400() throws Exception {
        RouteCheckRequest request = RouteCheckRequest.builder()
                .pickup(CoordinateRequest.builder().lat(new BigDecimal("10.9")).lng(new BigDecimal("106.8")).build())
                .build();

        mockMvc.perform(post("/api/v1/bookings/route-check")
                        .with(user(createMockCustomerUserDetails(10L, "customer@example.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.dropoff").exists());
    }

    // =========================================================================
    // 2. GET /api/v1/bookings (Lấy danh sách phân trang)
    // =========================================================================

    @Test
    @DisplayName("GET /api/v1/bookings - Thành công lấy danh sách có phân trang -> Trả về 200 OK")
    void getCustomerBookings_Success_Returns200WithPagination() throws Exception {
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");

        BookingSummaryResponse summary = BookingSummaryResponse.builder()
                .id(1)
                .bookingCode("BKG2610190001")
                .status(BookingStatus.NEW_PENDING_SURVEY)
                .finalAmount(new BigDecimal("1500000.00"))
                .pickupAddress("123 Lê Lợi, Q1, TP.HCM")
                .dropoffAddress("456 Nguyễn Thị Minh Khai, Q3, TP.HCM")
                .desiredStartAt(LocalDateTime.now().plusDays(1))
                .createdAt(LocalDateTime.now())
                .build();

        PageResponse<BookingSummaryResponse> pageResponse = PageResponse.<BookingSummaryResponse>builder()
                .pageNo(1)
                .pageSize(10)
                .totalPages(1)
                .totalElements(1)
                .last(true)
                .items(List.of(summary))
                .build();

        when(bookingService.getCustomerBookings(eq(10L), eq(null), any(Pageable.class))).thenReturn(pageResponse);

        mockMvc.perform(get("/api/v1/bookings")
                        .with(user(userDetails))
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.items[0].id").value(1))
                .andExpect(jsonPath("$.data.items[0].bookingCode").value("BKG2610190001"))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.pageNo").value(1));
    }

    @Test
    @DisplayName("GET /api/v1/bookings?status=PENDING_SURVEY - Lọc theo status -> Trả về 200 OK")
    void getCustomerBookings_WithStatusFilter_Returns200() throws Exception {
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");

        PageResponse<BookingSummaryResponse> emptyPage = PageResponse.<BookingSummaryResponse>builder()
                .pageNo(1)
                .pageSize(10)
                .totalPages(0)
                .totalElements(0)
                .last(true)
                .items(List.of())
                .build();

        when(bookingService.getCustomerBookings(eq(10L), eq(BookingStatus.NEW_PENDING_SURVEY), any(Pageable.class)))
                .thenReturn(emptyPage);

        mockMvc.perform(get("/api/v1/bookings")
                        .with(user(userDetails))
                        .param("status", "NEW_PENDING_SURVEY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    // =========================================================================
    // 3. GET /api/v1/bookings/{id} (Chi tiết đơn hàng)
    // =========================================================================

    @Test
    @DisplayName("GET /api/v1/bookings/{id} - Thành công lấy chi tiết đơn -> Trả về 200 OK")
    void getBookingById_Success_Returns200() throws Exception {
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");
        BookingDetailResponse response = createMockDetailResponse(1, 10L, "BKG2610190001", BookingStatus.NEW_PENDING_SURVEY);

        when(bookingService.getBookingById(eq(1), eq(10L))).thenReturn(response);

        mockMvc.perform(get("/api/v1/bookings/1")
                        .with(user(userDetails)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.bookingCode").value("BKG2610190001"));
    }

    @Test
    @DisplayName("GET /api/v1/bookings/{id} - Khách khác cố tình truy cập đơn (IDOR) -> Bị chặn 403 Forbidden")
    void getBookingById_ForbiddenIdor_Returns403() throws Exception {
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");

        when(bookingService.getBookingById(eq(99), eq(10L)))
                .thenThrow(new AppException(ErrorCode.ERR_BOOKING_FORBIDDEN));

        mockMvc.perform(get("/api/v1/bookings/99")
                        .with(user(userDetails)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_BOOKING_FORBIDDEN.getCode()));
    }

    @Test
    @DisplayName("GET /api/v1/bookings/{id} - Không tìm thấy đơn hàng -> Trả về 404 Not Found")
    void getBookingById_NotFound_Returns404() throws Exception {
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");

        when(bookingService.getBookingById(eq(999), eq(10L)))
                .thenThrow(new AppException(ErrorCode.ERR_BOOKING_NOT_FOUND, 999));

        mockMvc.perform(get("/api/v1/bookings/999")
                        .with(user(userDetails)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_BOOKING_NOT_FOUND.getCode()));
    }

    // =========================================================================
    // 4. PATCH /api/v1/bookings/{id}/cancel (Khách hủy đơn hàng)
    // =========================================================================

    @Test
    @DisplayName("PATCH /api/v1/bookings/{id}/cancel - Thành công hủy đơn -> Trả về 200 OK")
    void cancelBooking_Success_Returns200() throws Exception {
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");
        CancelBookingRequest request = CancelBookingRequest.builder()
                .reason("Khách hàng thay đổi kế hoạch dọn nhà")
                .build();

        BookingDetailResponse response = createMockDetailResponse(1, 10L, "BKG2610190001", BookingStatus.CANCELLED);

        when(bookingService.cancelBooking(eq(1), any(CancelBookingRequest.class), eq(10L)))
                .thenReturn(response);

        mockMvc.perform(patch("/api/v1/bookings/1/cancel")
                        .with(user(userDetails))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1000))
                .andExpect(jsonPath("$.message").value("Hủy đơn hàng thành công"))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    @DisplayName("PATCH /api/v1/bookings/{id}/cancel - Thiếu lý do hủy (reason rỗng) -> Trả về 400 Bad Request")
    void cancelBooking_BlankReason_Returns400BadRequest() throws Exception {
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");
        CancelBookingRequest request = CancelBookingRequest.builder()
                .reason("") // Vi phạm @NotBlank
                .build();

        mockMvc.perform(patch("/api/v1/bookings/1/cancel")
                        .with(user(userDetails))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_INVALID_INPUT.getCode()))
                .andExpect(jsonPath("$.errors.reason").exists());
    }

    @Test
    @DisplayName("PATCH /api/v1/bookings/{id}/cancel - Đơn đã ở trạng thái CONFIRMED -> Trả về 400 Bad Request")
    void cancelBooking_InvalidStatus_Returns400BadRequest() throws Exception {
        CustomUserDetails userDetails = createMockCustomerUserDetails(10L, "customer@example.com");
        CancelBookingRequest request = CancelBookingRequest.builder()
                .reason("Muốn hủy đơn gấp")
                .build();

        when(bookingService.cancelBooking(eq(1), any(CancelBookingRequest.class), eq(10L)))
                .thenThrow(new AppException(ErrorCode.ERR_BOOKING_INVALID_STATUS));

        mockMvc.perform(patch("/api/v1/bookings/1/cancel")
                        .with(user(userDetails))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.ERR_BOOKING_INVALID_STATUS.getCode()));
    }
}
