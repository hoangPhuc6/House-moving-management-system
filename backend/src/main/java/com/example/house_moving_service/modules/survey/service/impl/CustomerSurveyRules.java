package com.example.house_moving_service.modules.survey.service.impl;

import com.example.house_moving_service.modules.survey.entity.BookingSurvey;
import com.example.house_moving_service.modules.survey.enums.SurveyMethod;
import com.example.house_moving_service.modules.survey.enums.SurveyStatus;

import java.util.EnumSet;
import java.util.Set;

/**
 * Khách được làm gì với một lần khảo sát: dùng chung cho kiểm tra khi khách thao tác và cờ trả về cho giao diện,
 * để hai nơi không lệch nhau.
 */
final class CustomerSurveyRules {

    private static final Set<SurveyStatus> OPEN = EnumSet.of(SurveyStatus.PENDING, SurveyStatus.ASSIGNED);
    private static final Set<SurveyMethod> PHOTO_METHODS = EnumSet.of(SurveyMethod.PHOTO, SurveyMethod.VIDEO_CALL);

    private CustomerSurveyRules() {
    }

    /** Tự đổi ngày + khung giờ: chưa phân người và hình thức có lịch hẹn. */
    static boolean canReschedule(BookingSurvey survey) {
        return survey.getStatus() == SurveyStatus.PENDING && survey.getSurveyMethod().hasAppointment();
    }

    /** Tự đổi hình thức khảo sát: chưa phân người. */
    static boolean canChangeMethod(BookingSurvey survey) {
        return survey.getStatus() == SurveyStatus.PENDING;
    }

    /** Tự gửi / xóa ảnh của mình: khảo sát qua ảnh hoặc gọi video, còn PENDING / ASSIGNED. */
    static boolean canUploadPhotos(BookingSurvey survey) {
        return OPEN.contains(survey.getStatus()) && PHOTO_METHODS.contains(survey.getSurveyMethod());
    }

    /** Khách xóa được ảnh mình gửi khi khảo sát còn mở. */
    static boolean canDeletePhotos(BookingSurvey survey) {
        return OPEN.contains(survey.getStatus());
    }
}
