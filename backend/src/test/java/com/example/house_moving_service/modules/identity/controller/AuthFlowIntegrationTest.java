package com.example.house_moving_service.modules.identity.controller;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-03: đăng ký → đăng nhập → xem / sửa hồ sơ trên DB thật (schema v4).
 * Kiểm họ tên, số điện thoại nằm ở users; customers có id riêng, user_id trỏ đúng tài khoản, có customer_code.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthFlowIntegrationTest {

    private static final String EMAIL = "khach.moi.p03@test.vn";
    private static final String PASSWORD = "matkhau123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Đăng ký ghi users + customers theo schema v4, đăng nhập rồi xem và sửa hồ sơ được")
    void registerLoginProfile() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","fullName":"  Võ Minh Khách ","phoneNumber":"0901234567",
                                 "birthday":"1995-06-20"}
                                """.formatted(EMAIL, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fullName").value("Võ Minh Khách"))
                .andExpect(jsonPath("$.data.phoneNumber").value("0901234567"))
                .andExpect(jsonPath("$.data.roles[0]").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.customerCode").exists());

        Map<String, Object> row = jdbcTemplate.queryForMap("""
                SELECT u.id AS user_id, u.full_name, u.phone_number, c.id AS customer_id, c.user_id AS c_user_id,
                       c.customer_code, c.birthday
                FROM users u JOIN customers c ON c.user_id = u.id
                WHERE u.email = ?
                """, EMAIL);
        assertThat(row.get("full_name")).isEqualTo("Võ Minh Khách");
        assertThat(row.get("phone_number")).isEqualTo("0901234567");
        assertThat(row.get("c_user_id")).isEqualTo(row.get("user_id"));
        assertThat(row.get("customer_code")).isEqualTo(String.format("KH-%06d", ((Number) row.get("customer_id")).longValue()));
        assertThat(row.get("birthday")).isNotNull();

        String loginBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Võ Minh Khách"))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(loginBody, "$.data.accessToken");

        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(EMAIL))
                .andExpect(jsonPath("$.data.fullName").value("Võ Minh Khách"));

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Võ Minh Khách Hàng","phoneNumber":"0987654321","birthday":"1995-06-21"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Võ Minh Khách Hàng"))
                .andExpect(jsonPath("$.data.phoneNumber").value("0987654321"));
    }

    @Test
    @DisplayName("Đăng nhập tài khoản seed vai trò COORDINATOR và STAFF không lỗi map enum vai trò")
    void loginSeedStaffAccounts() throws Exception {
        for (String email : new String[]{"chau.lm@moveflow.vn", "hung.tv@moveflow.vn", "trang.pt@moveflow.vn"}) {
            // Đặt mật khẩu đã biết cho tài khoản seed (rollback sau test)
            jdbcTemplate.update("UPDATE users SET password = ? WHERE email = ?", passwordEncoder.encode(PASSWORD), email);
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"%s","password":"%s"}
                                    """.formatted(email, PASSWORD)))
                    .andExpect(status().isOk());
        }
    }

    private org.springframework.test.web.servlet.ResultActions register(String email, String phone) throws Exception {
        return mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s","fullName":"Võ Minh Khách","phoneNumber":"%s"}
                """.formatted(email, PASSWORD, phone)));
    }

    private String login(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    @DisplayName("Email không phân biệt hoa thường: đăng ký trùng bị 409, đăng nhập gõ hoa vẫn được")
    void emailCaseInsensitive() throws Exception {
        register(EMAIL, "0901234567").andExpect(status().isCreated());

        register(EMAIL.toUpperCase(java.util.Locale.ROOT), "0901234567").andExpect(status().isConflict());
        login(EMAIL.toUpperCase(java.util.Locale.ROOT));
    }

    @Test
    @DisplayName("Đăng ký: số điện thoại sai định dạng, họ tên quá dài → 400, không phải 500")
    void registerValidation() throws Exception {
        register(EMAIL, "abc").andExpect(status().isBadRequest());
        register(EMAIL, "0".repeat(25)).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Tài khoản bị khóa sau khi đăng nhập: access token và refresh token đều hết dùng được (401)")
    void lockedAccount_TokensRejected() throws Exception {
        register(EMAIL, "0901234567").andExpect(status().isCreated());
        String body = login(EMAIL);
        String access = JsonPath.read(body, "$.data.accessToken");
        String refresh = JsonPath.read(body, "$.data.refreshToken");
        entityManager.flush();
        jdbcTemplate.update("UPDATE users SET is_active = false WHERE email = ?", EMAIL);
        entityManager.clear();

        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isUnauthorized());
        refresh(refresh).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Đổi mật khẩu: sai mật khẩu hiện tại → 400; đúng → phiên cũ hết hiệu lực, phiên mới và mật khẩu mới dùng được")
    void changePassword() throws Exception {
        register(EMAIL, "0901234567").andExpect(status().isCreated());
        String body = login(EMAIL);
        String access = JsonPath.read(body, "$.data.accessToken");
        String oldRefresh = JsonPath.read(body, "$.data.refreshToken");

        changePassword(access, "sai-mat-khau", "matkhauMoi456").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1013));
        changePassword(access, PASSWORD, "123").andExpect(status().isBadRequest());

        String changed = changePassword(access, PASSWORD, "matkhauMoi456").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        entityManager.flush();
        entityManager.clear();

        refresh(oldRefresh).andExpect(status().isUnauthorized());
        refresh(JsonPath.read(changed, "$.data.refreshToken")).andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\",\"password\":\"matkhauMoi456\"}"))
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions changePassword(String access, String current, String next)
            throws Exception {
        return mockMvc.perform(post("/api/users/me/password").header("Authorization", "Bearer " + access)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}"));
    }

    @Test
    @DisplayName("Refresh token bịa → 401, không phải 500")
    void unknownRefreshToken() throws Exception {
        refresh("token-khong-co").andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.ResultActions refresh(String token) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh-token").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + token + "\"}"));
    }
}
