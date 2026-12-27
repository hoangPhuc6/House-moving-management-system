/**
 * Phường / xã MoveFlow nhận đơn: toàn bộ TP.HCM trước sáp nhập (trừ xã đảo Thạnh An) và vài phường lân cận,
 * tên theo Nghị quyết 1685/NQ-UBTVQH15 (từ 01/07/2025), kèm tọa độ tâm gần đúng [vĩ độ, kinh độ].
 *
 * Backend cần tọa độ để tính km và phí ngoài vùng; khi khách không chọn địa chỉ từ gợi ý bản đồ thì lấy tâm phường, có thể lệch khoảng 1 km
 * (xã ngoại thành lệch hơn). Người khảo sát chốt lại số km thật trước khi gửi báo giá.
 */
export const HCM_WARDS: Record<string, [number, number]> = {
  'Phường Sài Gòn': [10.7769, 106.7009], 'Phường Bến Thành': [10.7725, 106.698], 'Phường Tân Định': [10.7905, 106.6905], 'Phường Cầu Ông Lãnh': [10.766, 106.696],
  'Phường Bàn Cờ': [10.773, 106.68], 'Phường Xuân Hòa': [10.782, 106.688], 'Phường Nhiêu Lộc': [10.787, 106.68],
  'Phường Vĩnh Hội': [10.757, 106.701], 'Phường Khánh Hội': [10.76, 106.703], 'Phường Xóm Chiếu': [10.761, 106.711],
  'Phường Chợ Quán': [10.756, 106.682], 'Phường An Đông': [10.757, 106.669], 'Phường Chợ Lớn': [10.753, 106.659],
  'Phường Bình Tây': [10.748, 106.65], 'Phường Bình Tiên': [10.744, 106.643], 'Phường Bình Phú': [10.739, 106.632], 'Phường Phú Lâm': [10.753, 106.633],
  'Phường Tân Thuận': [10.752, 106.73], 'Phường Tân Hưng': [10.745, 106.7], 'Phường Tân Mỹ': [10.735, 106.72], 'Phường Phú Thuận': [10.73, 106.74],
  'Phường Chánh Hưng': [10.742, 106.673], 'Phường Phú Định': [10.736, 106.64], 'Phường Bình Đông': [10.722, 106.63],
  'Phường Diên Hồng': [10.765, 106.664], 'Phường Vườn Lài': [10.766, 106.671], 'Phường Hòa Hưng': [10.778, 106.667],
  'Phường Minh Phụng': [10.757, 106.645], 'Phường Bình Thới': [10.763, 106.645], 'Phường Hòa Bình': [10.768, 106.646], 'Phường Phú Thọ': [10.768, 106.655],
  'Phường Đông Hưng Thuận': [10.838, 106.628], 'Phường Trung Mỹ Tây': [10.856, 106.614], 'Phường Tân Thới Hiệp': [10.867, 106.633], 'Phường Thới An': [10.879, 106.652], 'Phường An Phú Đông': [10.862, 106.695],
  'Phường An Lạc': [10.724, 106.612], 'Phường Bình Tân': [10.748, 106.606], 'Phường Tân Tạo': [10.742, 106.592], 'Phường Bình Trị Đông': [10.76, 106.617], 'Phường Bình Hưng Hòa': [10.795, 106.605],
  'Phường Bình Thạnh': [10.803, 106.696], 'Phường Gia Định': [10.809, 106.693], 'Phường Bình Lợi Trung': [10.823, 106.705], 'Phường Thạnh Mỹ Tây': [10.804, 106.718], 'Phường Bình Quới': [10.82, 106.73],
  'Phường Gò Vấp': [10.827, 106.688], 'Phường Hạnh Thông': [10.824, 106.68], 'Phường An Nhơn': [10.84, 106.678], 'Phường An Hội Đông': [10.852, 106.668], 'Phường Thông Tây Hội': [10.838, 106.664], 'Phường An Hội Tây': [10.842, 106.64],
  'Phường Đức Nhuận': [10.805, 106.677], 'Phường Cầu Kiệu': [10.797, 106.686], 'Phường Phú Nhuận': [10.797, 106.676],
  'Phường Tân Sơn Hòa': [10.797, 106.661], 'Phường Tân Sơn Nhất': [10.802, 106.658], 'Phường Tân Hòa': [10.78, 106.652], 'Phường Bảy Hiền': [10.791, 106.647], 'Phường Tân Bình': [10.801, 106.643], 'Phường Tân Sơn': [10.819, 106.637],
  'Phường Tây Thạnh': [10.811, 106.625], 'Phường Tân Sơn Nhì': [10.799, 106.63], 'Phường Phú Thọ Hòa': [10.785, 106.628], 'Phường Tân Phú': [10.776, 106.641], 'Phường Phú Thạnh': [10.777, 106.628],
  'Phường An Khánh': [10.787, 106.73], 'Phường Thủ Đức': [10.85, 106.755], 'Phường Linh Xuân': [10.88, 106.77], 'Phường Long Bình': [10.845, 106.835], 'Phường Hiệp Bình': [10.838, 106.722], 'Phường Tam Bình': [10.864, 106.738], 'Phường Tăng Nhơn Phú': [10.842, 106.785], 'Phường Phước Long': [10.822, 106.77], 'Phường Long Phước': [10.808, 106.86], 'Phường Long Trường': [10.805, 106.815], 'Phường Cát Lái': [10.773, 106.785], 'Phường Bình Trưng': [10.787, 106.77],
  'Phường Thủ Dầu Một': [10.98, 106.655], 'Phường Phú Lợi': [10.983, 106.685], 'Phường Dĩ An': [10.905, 106.77], 'Phường Đông Hòa': [10.895, 106.79], 'Phường Tân Đông Hiệp': [10.93, 106.77], 'Phường Lái Thiêu': [10.905, 106.7], 'Phường Thuận An': [10.94, 106.68], 'Phường Thuận Giao': [10.955, 106.715], 'Phường Bình Hòa': [10.905, 106.725], 'Phường An Phú': [10.945, 106.745], 'Phường Vũng Tàu': [10.346, 107.084],
  'Xã Vĩnh Lộc': [10.81, 106.565], 'Xã Tân Vĩnh Lộc': [10.785, 106.56], 'Xã Bình Lợi': [10.753, 106.505], 'Xã Tân Nhựt': [10.712, 106.56], 'Xã Bình Chánh': [10.665, 106.573], 'Xã Hưng Long': [10.668, 106.62], 'Xã Bình Hưng': [10.722, 106.672],
  'Xã Đông Thạnh': [10.905, 106.642], 'Xã Hóc Môn': [10.887, 106.593], 'Xã Xuân Thới Sơn': [10.875, 106.555], 'Xã Bà Điểm': [10.842, 106.598],
  'Xã Củ Chi': [10.973, 106.493], 'Xã Tân An Hội': [10.96, 106.475], 'Xã Phú Hòa Đông': [11.01, 106.555], 'Xã Bình Mỹ': [10.945, 106.63], 'Xã Nhuận Đức': [11.04, 106.49], 'Xã An Nhơn Tây': [11.085, 106.478], 'Xã Thái Mỹ': [10.985, 106.395],
  'Xã Nhà Bè': [10.695, 106.735], 'Xã Hiệp Phước': [10.632, 106.745], 'Xã Bình Khánh': [10.642, 106.785], 'Xã An Thới Đông': [10.565, 106.79], 'Xã Cần Giờ': [10.412, 106.955],
};
