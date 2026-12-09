package com.example.house_moving_service.modules.scheduling.dto.request;

import com.example.house_moving_service.modules.survey.enums.AttachmentStage;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Leader ghi tình trạng một món đồ: PICKUP (lúc bốc) hoặc DROPOFF (sau khi giao); rỗng = xóa. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecordItemConditionRequest {

    @NotNull(message = "Giai đoạn không được để trống (PICKUP / DROPOFF)")
    private AttachmentStage stage;

    @Size(max = 1000, message = "Tình trạng tối đa 1000 ký tự")
    private String condition;
}
