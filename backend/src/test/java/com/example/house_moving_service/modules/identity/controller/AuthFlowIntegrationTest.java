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
}
