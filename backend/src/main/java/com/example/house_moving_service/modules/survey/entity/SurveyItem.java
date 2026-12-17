package com.example.house_moving_service.modules.survey.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Một món đồ trong danh sách đồ của đơn (survey_items), người khảo sát lập từ ảnh khách gửi hoặc khảo sát thực tế.
 * Tình trạng lúc bốc và lúc giao do đội vận chuyển ghi qua hàm của phần khảo sát.
 */
@Entity
@Table(name = "survey_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SurveyItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "survey_id", nullable = false)
    private BookingSurvey survey;

    @Column(name = "item_name", nullable = false, length = 255)
    private String itemName;

    @Builder.Default
    @Column(name = "quantity", nullable = false)
    private Integer quantity = 1;

    @Builder.Default
    @Column(name = "is_fragile", nullable = false)
    private Boolean isFragile = false;

    @Builder.Default
    @Column(name = "disassembly_required", nullable = false)
    private Boolean disassemblyRequired = false;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    // Leader ghi tại điểm đi; null = chưa kiểm
    @Column(name = "pickup_condition", columnDefinition = "text")
    private String pickupCondition;

    // Leader ghi sau khi giao; null = chưa kiểm
    @Column(name = "dropoff_condition", columnDefinition = "text")
    private String dropoffCondition;
}
