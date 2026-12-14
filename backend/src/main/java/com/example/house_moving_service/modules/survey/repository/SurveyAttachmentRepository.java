package com.example.house_moving_service.modules.survey.repository;

import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.example.house_moving_service.modules.survey.entity.SurveyAttachment;
import com.example.house_moving_service.modules.survey.enums.AttachmentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SurveyAttachmentRepository extends JpaRepository<SurveyAttachment, Integer> {

    List<SurveyAttachment> findAllBySurveyIdOrderByCreatedAtAsc(Integer surveyId);

    long countBySurveyId(Integer surveyId);

    // Ảnh của một món đồ
    List<SurveyAttachment> findAllBySurveyItemIdOrderByCreatedAtAsc(Integer surveyItemId);

    // Đếm theo loại (giới hạn số video của một lần khảo sát)
    long countBySurveyIdAndFileType(Integer surveyId, AttachmentType fileType);

    // Chỉ lấy tệp thuộc đúng lần khảo sát đó (chống truyền id tệp của khảo sát khác)
    Optional<SurveyAttachment> findByIdAndSurveyId(Integer id, Integer surveyId);

    /** Số tệp của một lần khảo sát. */
    interface SurveyCount {
        Integer getSurveyId();

        Long getTotal();
    }

    // Số tệp của nhiều lần khảo sát trong một truy vấn (danh sách khảo sát)
    @Query("SELECT a.survey.id AS surveyId, COUNT(a) AS total FROM SurveyAttachment a WHERE a.survey.id IN :surveyIds GROUP BY a.survey.id")
    List<SurveyCount> countBySurveyIds(@Param("surveyIds") Collection<Integer> surveyIds);

    /** Họ tên tài khoản người tải (users.full_name), đọc bằng SQL: người tải có thể là khách, không có hồ sơ staff. */
    @Query(value = "SELECT full_name FROM users WHERE id = :userId", nativeQuery = true)
    Optional<String> findUserFullName(@Param("userId") Long userId);
}
