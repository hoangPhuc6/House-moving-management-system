package com.example.house_moving_service.modules.survey.entity;

import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.survey.enums.AttachmentSource;
import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import com.example.house_moving_service.modules.survey.enums.AttachmentType;
import com.example.house_moving_service.modules.survey.enums.PhotoCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "survey_attachments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SurveyAttachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "survey_id", nullable = false)
    private BookingSurvey survey;

    // Ảnh của một món đồ cụ thể; null = ảnh chung (phòng, lối đi, chỗ đỗ xe...)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "survey_item_id")
    private SurveyItem surveyItem;

    // Key / public_id của nơi lưu trữ, URL truy cập được sinh khi đọc
    @Column(name = "file_url", nullable = false, length = 1000)
    private String fileUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "file_type", nullable = false, length = 50)
    private AttachmentType fileType;

    // Ảnh chụp cái gì; mặc định OTHER
    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 50)
    private PhotoCategory category;

    // Giai đoạn chụp; mặc định SURVEY
    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, length = 50)
    private AttachmentStage stage;

    // Mô tả ngắn, ví dụ "Thang bộ - điểm đi"
    @Column(name = "subject", length = 255)
    private String subject;

    // Ai tải lên; bảng không có giá trị mặc định nên nơi tạo phải gán
    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 50)
    private AttachmentSource source;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by")
    private User uploadedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (this.fileType == null) {
            this.fileType = AttachmentType.IMAGE;
        }
        if (this.category == null) {
            this.category = PhotoCategory.OTHER;
        }
        if (this.stage == null) {
            this.stage = AttachmentStage.SURVEY;
        }
    }
}
