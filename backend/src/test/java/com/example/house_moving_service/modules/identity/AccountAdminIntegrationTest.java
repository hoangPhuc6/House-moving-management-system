package com.example.house_moving_service.modules.identity;

import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRouteRepository;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.event.PasswordLinkIssuedEvent;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import com.example.house_moving_service.modules.survey.SurveyDbFixture;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;
import com.example.house_moving_service.modules.survey.repository.BookingSurveyRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Quản lý tài khoản và quên mật khẩu qua HTTP trên PostgreSQL thật; rollback sau mỗi test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class AccountAdminIntegrationTest {

    private static final String ADMIN = "trang.pt@moveflow.vn";
    private static final String PASSWORD = "matkhau123";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private EntityManager entityManager;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingRouteRepository bookingRouteRepository;
    @Autowired private BookingSurveyRepository bookingSurveyRepository;
    @Autowired private ApplicationEvents events;
    @Autowired private StaffLookupService staffLookupService;

    private String adminToken;
    private SurveyDbFixture fixture;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("UPDATE users SET password = ?", passwordEncoder.encode(PASSWORD));
        fixture = new SurveyDbFixture(jdbc, entityManager, bookingRepository, bookingRouteRepository, bookingSurveyRepository);
        adminToken = token(ADMIN, PASSWORD);
    }

    private ResultActions login(String email, String password) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    private String token(String email, String password) throws Exception {
        return JsonPath.read(login(email, password).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                "$.data.accessToken");
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return mockMvc.perform(request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions admin(MockHttpServletRequestBuilder request, String body) throws Exception {
        return call(request, adminToken, body);
    }

    private ResultActions anonymous(String path, String body) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String lastLinkToken() {
        String link = events.stream(PasswordLinkIssuedEvent.class).reduce((a, b) -> b).orElseThrow().link();
        return link.substring(link.indexOf("#token=") + 7);
    }

    private long linkCount() {
        return events.stream(PasswordLinkIssuedEvent.class).count();
    }

    private static final String NEW_DRIVER = """
            {"email":"%s","fullName":"Lê Tài Xế","phoneNumber":"0905556667","role":"STAFF",
             "staffProfile":{"skills":["DRIVE","LOAD"],"licenseClass":"C","licenseExpiresAt":"2030-05-01"}}""";

    @Test
    @DisplayName("Tạo nhân viên: có hồ sơ, mã NV kế tiếp, kỹ năng; chưa cấu hình SMTP thì trả liên kết; đặt mật khẩu rồi đăng nhập được")
    void createStaffThenSetPassword() throws Exception {
        admin(post("/api/v1/admin/users"), NEW_DRIVER.formatted("Tai.Xe@moveflow.vn"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value("tai.xe@moveflow.vn"))
                .andExpect(jsonPath("$.data.role").value("STAFF"))
                .andExpect(jsonPath("$.data.staff.staffCode").value("NV-018"))
                .andExpect(jsonPath("$.data.staff.skills[0]").value("DRIVE"))
                .andExpect(jsonPath("$.data.emailVerified").value(false))
                .andExpect(jsonPath("$.data.setupLink").value(containsString("/reset-password#token=")));

        admin(post("/api/v1/admin/users"), NEW_DRIVER.formatted("tai.xe@moveflow.vn")).andExpect(status().isConflict());

        String token = lastLinkToken();
        // Chỉ lưu băm của mã
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM password_reset_tokens WHERE token_hash = ?", Integer.class, token)).isZero();
        anonymous("/api/auth/reset-password", "{\"token\":\"" + token + "\",\"newPassword\":\"moi12345\"}").andExpect(status().isOk());
        login("tai.xe@moveflow.vn", "moi12345").andExpect(status().isOk());
        // Dùng một lần
        anonymous("/api/auth/reset-password", "{\"token\":\"" + token + "\",\"newPassword\":\"khac12345\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(1009));
    }

    @Test
    @DisplayName("Tạo Điều phối: có hồ sơ và mã NV để tính lương, không có kỹ năng; sửa được ngày vào làm; không nằm trong nhân viên xếp đội")
    void createCoordinator() throws Exception {
        String body = admin(post("/api/v1/admin/users"), """
                {"email":"dp2@moveflow.vn","fullName":"Điều Phối Hai","role":"COORDINATOR","hireDate":"2026-03-02"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.staff.staffCode").value("NV-018"))
                .andExpect(jsonPath("$.data.staff.hireDate").value("2026-03-02"))
                .andExpect(jsonPath("$.data.staff.skills.length()").value(0))
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.data.id");
        admin(put("/api/v1/admin/users/" + id), "{\"fullName\":\"Điều Phối Hai\",\"hireDate\":\"2026-04-01\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.staff.hireDate").value("2026-04-01"));
        // Không gửi ngày thì giữ như cũ
        admin(put("/api/v1/admin/users/" + id), "{\"fullName\":\"Điều Phối Hai\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.staff.hireDate").value("2026-04-01"));
        assertThat(staffLookupService.findActiveByRole(RoleCode.STAFF)).extracting("userId")
                .isNotEmpty().doesNotContain(id.longValue(), fixture.userId("chau.lm@moveflow.vn"));
    }

    @Test
    @DisplayName("Tạo tài khoản sai: tài xế thiếu bằng lái, nhân viên thiếu hồ sơ, trùng mã nhân viên")
    void createValidation() throws Exception {
        admin(post("/api/v1/admin/users"), """
                {"email":"a@b.vn","fullName":"A","role":"STAFF","staffProfile":{"skills":["DRIVE"]}}""").andExpect(status().isBadRequest());
        admin(post("/api/v1/admin/users"), """
                {"email":"a2@b.vn","fullName":"A","role":"STAFF"}""").andExpect(status().isBadRequest());
        admin(post("/api/v1/admin/users"), """
                {"email":"a3@b.vn","fullName":"A","role":"STAFF","staffProfile":{"staffCode":"NV-014","skills":["LOAD"]}}""")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(1011));
    }

    @Test
    @DisplayName("Danh sách: tìm theo mã nhân viên, lọc vai trò; chỉ Admin gọi được")
    void searchAndAccess() throws Exception {
        admin(get("/api/v1/admin/users?keyword=nv-014"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].email").value("hung.tv@moveflow.vn"));
        admin(get("/api/v1/admin/users?role=STAFF&isActive=true&size=100"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].email").value(hasItem("khoi.pm@moveflow.vn")));
        call(get("/api/v1/admin/users"), token("chau.lm@moveflow.vn", PASSWORD), "").andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Khóa: phiên cũ bị từ chối ngay, mở lại dùng được; không tự khóa hay đổi vai trò của mình")
    void lockAndSelfGuard() throws Exception {
        Long customer = fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL);
        String customerToken = token(SurveyDbFixture.CUSTOMER_EMAIL, PASSWORD);
        admin(patch("/api/v1/admin/users/" + customer + "/active"), "{\"isActive\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(false));
        call(get("/api/users/me"), customerToken, "").andExpect(status().isUnauthorized());
        login(SurveyDbFixture.CUSTOMER_EMAIL, PASSWORD).andExpect(status().isUnauthorized());
        admin(patch("/api/v1/admin/users/" + customer + "/active"), "{\"isActive\":true}").andExpect(status().isOk());
        login(SurveyDbFixture.CUSTOMER_EMAIL, PASSWORD).andExpect(status().isOk());

        Long self = fixture.userId(ADMIN);
        admin(patch("/api/v1/admin/users/" + self + "/active"), "{\"isActive\":false}").andExpect(status().isConflict());
        admin(patch("/api/v1/admin/users/" + self + "/role"), "{\"role\":\"STAFF\"}").andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Đổi vai trò: nhân viên còn khảo sát thì chặn; hết việc thì đổi được; sang Điều phối vẫn đang làm, sang Khách thì nghỉ việc; quay lại thì kích hoạt")
    void changeRole() throws Exception {
        Long hung = fixture.userId(SurveyDbFixture.HUNG);
        var survey = fixture.survey(fixture.booking("BK-ACC-01", LocalDateTime.of(2030, 3, 1, 8, 0)), SurveyMethod.PHOTO,
                SurveyStatus.ASSIGNED, null, null, SurveyDbFixture.HUNG);
        admin(patch("/api/v1/admin/users/" + hung + "/role"), "{\"role\":\"COORDINATOR\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(1012))
                .andExpect(jsonPath("$.message").value(containsString("BK-ACC-01")));
        // Khóa thì vẫn được, kèm danh sách việc cần chuyển
        admin(patch("/api/v1/admin/users/" + hung + "/active"), "{\"isActive\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.openWork[0]").value("khảo sát đơn BK-ACC-01"));

        jdbc.update("UPDATE booking_surveys SET status = 'CANCELLED' WHERE id = ?", survey.getId());
        admin(patch("/api/v1/admin/users/" + hung + "/role"), "{\"role\":\"COORDINATOR\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles.length()").value(1))
                .andExpect(jsonPath("$.data.staff.workStatus").value("ACTIVE"));
        admin(patch("/api/v1/admin/users/" + hung + "/role"), "{\"role\":\"CUSTOMER\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.staff.workStatus").value("RESIGNED"));
        admin(patch("/api/v1/admin/users/" + hung + "/role"), "{\"role\":\"STAFF\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.staff.staffCode").value("NV-014"))
                .andExpect(jsonPath("$.data.staff.workStatus").value("ACTIVE"));
    }

    @Test
    @DisplayName("Khách còn đơn mở thì không đổi vai trò được; sửa hồ sơ nhân viên lưu kỹ năng và bằng lái")
    void customerOpenBookingAndStaffProfile() throws Exception {
        fixture.booking("BK-ACC-02", LocalDateTime.of(2030, 3, 1, 8, 0), BookingStatus.NEW_PENDING_SURVEY);
        admin(patch("/api/v1/admin/users/" + fixture.userId(SurveyDbFixture.CUSTOMER_EMAIL) + "/role"), "{\"role\":\"STAFF\"}")
                .andExpect(status().isConflict());

        Long thinh = fixture.userId(SurveyDbFixture.THINH);
        admin(put("/api/v1/admin/users/" + thinh + "/staff-profile"), """
                {"staffCode":"NV-115","skills":["LOAD","DRIVE"],"licenseClass":"B2","licenseExpiresAt":"2031-01-01","workStatus":"ACTIVE"}""")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.staff.staffCode").value("NV-115"));
        entityManager.flush();
        assertThat(jdbc.queryForList("SELECT skill FROM staff_skills k JOIN staff s ON s.id = k.staff_id WHERE s.user_id = ? ORDER BY 1",
                String.class, thinh)).containsExactly("DRIVE", "LOAD");
        admin(put("/api/v1/admin/users/" + thinh), "{\"fullName\":\"Nguyễn Đức Thịnh A\",\"phoneNumber\":\"0911222333\"}")
                .andExpect(status().isOk());
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT full_name FROM staff WHERE user_id = ?", String.class, thinh)).isEqualTo("Nguyễn Đức Thịnh A");
    }

    @Test
    @DisplayName("Quên mật khẩu: email lạ và email thật trả lời giống nhau; bấm lại ngay không gửi thêm; đổi xong refresh token cũ hết dùng")
    void forgotPassword() throws Exception {
        String unknown = anonymous("/api/auth/forgot-password", "{\"email\":\"khong.co@test.vn\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(linkCount()).isZero();

        String refresh = JsonPath.read(login(SurveyDbFixture.CUSTOMER_EMAIL, PASSWORD).andReturn().getResponse().getContentAsString(),
                "$.data.refreshToken");
        String known = anonymous("/api/auth/forgot-password", "{\"email\":\"LAN.nguyen@gmail.com\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(known, "$.message")).isEqualTo(JsonPath.read(unknown, "$.message"));
        anonymous("/api/auth/forgot-password", "{\"email\":\"lan.nguyen@gmail.com\"}").andExpect(status().isOk());
        assertThat(linkCount()).isEqualTo(1);

        String token = lastLinkToken();
        anonymous("/api/auth/reset-password", "{\"token\":\"" + token + "\",\"newPassword\":\"123\"}").andExpect(status().isBadRequest());
        anonymous("/api/auth/reset-password", "{\"token\":\"" + token + "\",\"newPassword\":\"moi12345\"}").andExpect(status().isOk());
        login(SurveyDbFixture.CUSTOMER_EMAIL, PASSWORD).andExpect(status().isUnauthorized());
        login(SurveyDbFixture.CUSTOMER_EMAIL, "moi12345").andExpect(status().isOk());
        anonymous("/api/auth/refresh-token", "{\"refreshToken\":\"" + refresh + "\"}").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Liên kết quá hạn hoặc tài khoản đã khóa thì không đổi được mật khẩu; xin liên kết mới thì cái cũ hết hiệu lực")
    void expiredOrReplacedLink() throws Exception {
        anonymous("/api/auth/forgot-password", "{\"email\":\"lan.nguyen@gmail.com\"}");
        String first = lastLinkToken();
        entityManager.flush();
        jdbc.update("UPDATE password_reset_tokens SET created_at = now() - interval '5 minutes'");
        anonymous("/api/auth/forgot-password", "{\"email\":\"lan.nguyen@gmail.com\"}");
        String second = lastLinkToken();
        assertThat(second).isNotEqualTo(first);
        anonymous("/api/auth/reset-password", "{\"token\":\"" + first + "\",\"newPassword\":\"moi12345\"}").andExpect(status().isBadRequest());

        entityManager.flush();
        jdbc.update("UPDATE password_reset_tokens SET expires_at = now() - interval '1 second'");
        anonymous("/api/auth/reset-password", "{\"token\":\"" + second + "\",\"newPassword\":\"moi12345\"}").andExpect(status().isBadRequest());

        jdbc.update("UPDATE password_reset_tokens SET created_at = now() - interval '5 minutes'");
        jdbc.update("UPDATE users SET is_active = false WHERE email = 'lan.nguyen@gmail.com'");
        long before = linkCount();
        anonymous("/api/auth/forgot-password", "{\"email\":\"lan.nguyen@gmail.com\"}").andExpect(status().isOk());
        assertThat(linkCount()).isEqualTo(before);
    }
}
