package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.dto.request.AssignSurveyStaffRequest;
import com.example.house_moving_service.modules.survey.dto.request.CancelSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.CreateSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.FailSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.RescheduleSurveyRequest;
import com.example.house_moving_service.modules.survey.dto.request.ResurveyRequest;
import com.example.house_moving_service.modules.survey.dto.response.SurveyDetailResponse;

/**
 * Các thao tác ghi trên lịch khảo sát dành cho Admin / Dispatcher. Phần chỉ đọc nằm ở SurveyQueryService.
 */
public interface SurveyManagementService {

    /**
     * Tạo lịch khảo sát cho booking đang PENDING / PENDING_SURVEY và chưa có lịch nào đang hoạt động.
     * Đủ ngày + khung giờ + nhân viên → CONFIRMED, thiếu → PENDING. Không đổi trạng thái booking.
     */
    SurveyDetailResponse create(CreateSurveyRequest request, Long actorId);

    /**
     * Phân công / đổi MOVER cho lịch PENDING / CONFIRMED; ngày và khung giờ giữ nguyên.
     * Lịch đã có ngày + khung giờ thì kiểm tra trùng lịch cho người mới; chưa có thì chỉ kiểm tra người hợp lệ.
     * Phân công lại đúng người đang phụ trách thì không đổi gì.
     */
    SurveyDetailResponse assign(Integer id, AssignSurveyStaffRequest request, Long actorId);

    /**
     * Dời lịch hẹn (ngày, khung giờ, có thể kèm đổi người / phương thức) cho lịch PENDING / CONFIRMED.
     * Đã bắt đầu khảo sát thì không dời được; khảo sát xong muốn làm lại thì dùng khảo sát lại.
     */
    SurveyDetailResponse reschedule(Integer id, RescheduleSurveyRequest request, Long actorId);

    /**
     * Hủy lịch chưa diễn ra (PENDING / CONFIRMED) → CANCELLED. Không đổi trạng thái booking, không đụng báo giá;
     * dispatcher tạo lịch mới sau nếu cần.
     */
    SurveyDetailResponse cancel(Integer id, CancelSurveyRequest request, Long actorId);

    /**
     * Khảo sát thất bại (khách vắng, không liên lạc được...) khi lần khảo sát đang ASSIGNED: lần này → CANCELLED, tự tạo
     * lần mới PENDING cùng hình thức (chưa có ngày, khung giờ, người; Điều phối hẹn lại và phân người), chép danh sách đồ
     * từ lần gần nhất có đồ; nhật ký đơn SURVEY_FAILED kèm lý do. Trả chi tiết lần MỚI. Không kiểm tra ai được gọi:
     * luồng người khảo sát tự kiểm tra quyền sở hữu trước khi gọi.
     */
    SurveyDetailResponse fail(Integer id, FailSurveyRequest request, Long actorId);

    /**
     * Điều phối cho khảo sát lại từ lần SUBMITTED mới nhất của đơn (đơn chờ khảo sát hoặc đã có báo giá chưa cọc, chưa có
     * báo giá ACCEPTED). Lần cũ giữ SUBMITTED (căn cứ của báo giá đã gửi); báo giá đang mở hết hiệu lực; đơn đã có báo giá
     * về NEW_PENDING_SURVEY; tạo lần mới (có thể kèm ngày / khung giờ / người), chép danh sách đồ từ lần gần nhất có đồ,
     * không chép ảnh. Trả chi tiết lần MỚI. Lỗi ở bất kỳ bước nào thì hoàn tác cả.
     */
    SurveyDetailResponse resurvey(Integer id, ResurveyRequest request, Long actorId);
}
