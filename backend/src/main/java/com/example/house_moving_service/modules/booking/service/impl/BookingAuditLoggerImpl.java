package com.example.house_moving_service.modules.booking.service.impl;

import com.example.house_moving_service.modules.booking.entity.Booking;
import com.example.house_moving_service.modules.booking.entity.BookingAuditLog;
import com.example.house_moving_service.modules.booking.enums.ActorRole;
import com.example.house_moving_service.modules.booking.enums.BookingStatus;
import com.example.house_moving_service.modules.booking.repository.BookingAuditLogRepository;
import com.example.house_moving_service.modules.booking.repository.BookingRepository;
import com.example.house_moving_service.modules.booking.service.BookingAuditLogger;
import com.example.house_moving_service.modules.identity.service.UserLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingAuditLoggerImpl implements BookingAuditLogger {

    // Vai trò theo thứ tự ưu tiên khi tài khoản có nhiều vai trò; gồm cả tên cũ của phần tài khoản
    private static final List<Map.Entry<String, ActorRole>> ROLE_PRIORITY = List.of(
            Map.entry("ADMIN", ActorRole.ADMIN),
            Map.entry("COORDINATOR", ActorRole.COORDINATOR),
            Map.entry("DISPATCHER", ActorRole.COORDINATOR),
            Map.entry("STAFF", ActorRole.STAFF),
            Map.entry("MOVER", ActorRole.STAFF),
            Map.entry("CUSTOMER", ActorRole.CUSTOMER));

    private final BookingAuditLogRepository bookingAuditLogRepository;
    private final BookingRepository bookingRepository;
    private final UserLookupService userLookupService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BookingAuditLog log(Integer bookingId, Long actorUserId, String action, String detail) {
        return logStatusChange(bookingId, actorUserId, action, detail, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BookingAuditLog logStatusChange(Integer bookingId, Long actorUserId, String action, String detail,
                                           BookingStatus oldStatus, BookingStatus newStatus) {
        Booking booking = bookingRepository.getReferenceById(bookingId);
        BookingAuditLog entry = BookingAuditLog.builder()
                .booking(booking)
                .actorUser(actorUserId != null ? userLookupService.getUserReference(actorUserId) : null)
                .actorRole(resolveActorRole(actorUserId))
                .action(action)
                .detail(detail)
                .oldStatus(oldStatus)
                .newStatus(newStatus)
                .build();
        return bookingAuditLogRepository.save(entry);
    }

    @Override
    @Transactional(readOnly = true)
    public ActorRole resolveActorRole(Long actorUserId) {
        if (actorUserId == null) {
            return ActorRole.SYSTEM;
        }
        List<String> codes = bookingAuditLogRepository.findRoleCodesByUserId(actorUserId);
        for (Map.Entry<String, ActorRole> role : ROLE_PRIORITY) {
            if (codes.contains(role.getKey())) {
                return role.getValue();
            }
        }
        log.warn("User id: {} has no known role {}, audit log uses CUSTOMER", actorUserId, codes);
        return ActorRole.CUSTOMER;
    }
}
