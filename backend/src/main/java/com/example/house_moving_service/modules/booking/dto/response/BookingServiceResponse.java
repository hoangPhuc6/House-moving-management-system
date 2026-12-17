package com.example.house_moving_service.modules.booking.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Dịch vụ khách yêu cầu lúc đặt; không có giá (giá xem ở báo giá). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
/** Dịch vụ khách yêu cầu lúc đặt; không có giá (giá xem ở báo giá). */
public class BookingServiceResponse {

    private Integer id;
    private Integer serviceId;
    private String serviceName;
    private String unit;
    private Integer quantity;
    private String note;
}

