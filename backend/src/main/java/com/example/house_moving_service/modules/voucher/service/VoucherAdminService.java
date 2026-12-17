package com.example.house_moving_service.modules.voucher.service;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.modules.voucher.dto.request.SaveVoucherRequest;
import com.example.house_moving_service.modules.voucher.dto.request.VoucherFilterRequest;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherResponse;
import org.springframework.data.domain.Pageable;

/**
 * Admin quản lý voucher: tạo, sửa, bật / tắt, xem số lượt đã dùng. Không có xóa: muốn ngừng thì tắt.
 *
 * <p>Voucher đã có lượt dùng chỉ sửa được tên, mô tả, ngày kết thúc và giới hạn lượt, vì báo giá phát sinh /
 * quyết toán tính lại số giảm theo voucher hiện tại; đổi mức giảm lúc đó sẽ làm đổi tiền của đơn đang chạy.
 */
public interface VoucherAdminService {

    PageResponse<VoucherResponse> search(VoucherFilterRequest filter, Pageable pageable);

    VoucherResponse getById(Integer id);

    VoucherResponse create(SaveVoucherRequest request, Long actorUserId);

    VoucherResponse update(Integer id, SaveVoucherRequest request);

    VoucherResponse setActive(Integer id, boolean active);
}
