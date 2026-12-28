package com.example.house_moving_service.modules.feedback;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class PublicFeedbackIntegrationTest {

    @Autowired private WebApplicationContext context;

    @Test
    @DisplayName("Khách chưa đăng nhập đọc được đánh giá công khai, không vào được danh sách của Admin")
    void anonymousReadsPublicFeedbackOnly() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/v1/feedback")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/v1/feedback/summary")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").isNumber());
        mvc.perform(get("/api/v1/admin/feedback")).andExpect(status().isUnauthorized());
    }
}
