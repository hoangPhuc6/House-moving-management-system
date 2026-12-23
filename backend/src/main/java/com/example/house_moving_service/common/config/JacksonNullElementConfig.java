package com.example.house_moving_service.common.config;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Phần tử null trong danh sách của request ({@code "vehicles": [null]}) bị từ chối ngay lúc đọc JSON (400). {@code @Valid}
 * bỏ qua phần tử null nên trước đây lọt vào service và thành NullPointerException (500).
 */
@Configuration
public class JacksonNullElementConfig {

    @Bean
    JsonMapperBuilderCustomizer rejectNullListElements() {
        return builder -> builder.withConfigOverride(List.class,
                override -> override.setNullHandling(JsonSetter.Value.forContentNulls(Nulls.FAIL)));
    }
}
