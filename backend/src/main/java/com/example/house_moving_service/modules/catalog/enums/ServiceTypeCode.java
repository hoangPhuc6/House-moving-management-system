package com.example.house_moving_service.modules.catalog.enums;

// Mã nhóm dịch vụ (cột service_types.code). Cố định 4 nhóm, gán khi tạo và không đổi được sau đó.
public enum ServiceTypeCode {
    // Nhân công bốc xếp, làm ngoài giờ
    LABOR,
    // Vật tư đóng gói bán cho khách
    PACKING,
    // Tháo lắp nội thất, thiết bị
    ASSEMBLY,
    // Phụ phí lầu, hẻm, phí chờ khách
    SURCHARGE
}
