package com.example.house_moving_service.modules.inventory.service;

/** Tra cứu phiếu vật tư cho module khác. */
public interface MaterialSlipLookupService {

    /**
     * P-07: phiếu vật tư của đơn đã RETURNED chưa (điều kiện để đơn COMPLETED). Đơn không có phiếu (TRUCK_ONLY, hoặc
     * FULL_PACKAGE không xuất vật tư) thì false: module gọi tự quyết định đơn đó có cần phiếu hay không.
     */
    boolean isSlipReturned(Integer bookingId);

    /** Đơn có phiếu vật tư (bất kể trạng thái) không. */
    boolean hasSlip(Integer bookingId);

    /**
     * Đơn có bước nhận vật tư tại kho không: đã có phiếu, hoặc báo giá hiệu lực có vật tư lấy được từ kho (Admin sẽ
     * lập phiếu). False thì đội bắt đầu làm luôn, không chờ kho.
     */
    boolean needsPickup(Integer bookingId);
}
