package com.example.house_moving_service.modules.quotation.dto.response;

import java.time.LocalDateTime;

/**
 * Đơn đã cọc đang chờ xếp đội: đã hứa với khách nên phải chừa xe và người dù chưa gán.
 *
 * @param startAt giờ xe đi khách đã chốt
 */
public record HeldOrder(Integer bookingId, LocalDateTime startAt, TripNeeds needs) {
}
