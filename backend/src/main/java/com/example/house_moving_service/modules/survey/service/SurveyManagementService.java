package com.example.house_moving_service.modules.survey.service;

import com.example.house_moving_service.modules.survey.dto.request.UnassignSurveyorRequest;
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
     * Tạo lần khảo sát (trường hợp đặc biệt; lần đầu tự tạo lúc khách đặt đơn) cho đơn NEW_PENDING_SURVEY chưa có lần
     * nào đang mở. Có người → ASSIGNED, chưa có → PENDING. Không đổi trạng thái đơn.
     */
    SurveyDetailResponse create(CreateSurveyRequest request, Long actorId);

    /**
     * Phân / đổi người khảo sát cho lần PENDING / ASSIGNED; ngày và khung giờ giữ nguyên. Có ngày + khung giờ thì kiểm
     * trùng lịch cho người mới; chưa có (qua ảnh) thì chỉ kiểm người hợp lệ. Phân lại đúng người đang phụ trách thì
     * không đổi gì.
     */
    SurveyDetailResponse assign(Integer id, AssignSurveyStaffRequest request, Long actorId);

    /**
     * Gỡ người khảo sát của lần ASSIGNED → PENDING, ngày và khung giờ giữ nguyên, để phân người khác sau. Đã nộp / đã hủy
     * / chưa phân ai → ERR_SURVEY_INVALID_STATUS.
     */
    SurveyDetailResponse unassign(Integer id, UnassignSurveyorRequest request, Long actorId);

    /**
     * Đổi lịch hẹn, hình thức, người cho lần PENDING / ASSIGNED. Đã nộp muốn làm lại thì dùng khảo sát lại.
     */
    SurveyDetailResponse reschedule(Integer id, RescheduleSurveyRequest request, Long actorId);

    /**
     * Hủy lần PENDING / ASSIGNED → CANCELLED. Không đổi trạng thái đơn, không đụng báo giá; Điều phối tạo lần mới
     * sau nếu cần.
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
