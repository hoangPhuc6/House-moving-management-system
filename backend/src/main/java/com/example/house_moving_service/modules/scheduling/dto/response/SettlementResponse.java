package com.example.house_moving_service.modules.scheduling.dto.response;

import com.example.house_moving_service.modules.quotation.dto.response.QuotationResponse;
import com.example.house_moving_service.modules.scheduling.enums.FieldStage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Quyết toán khách xem trước khi xác nhận: số tiền cuối, phí chờ, cọc đã trả, số còn phải trả. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SettlementResponse {

    /** Bản quyết toán chờ khách (SENT, không hạn) nếu có, ngược lại là bản đang hiệu lực. */
    private QuotationResponse quotation;
    /** true = quotation là bản đang chờ khách chấp nhận (xác nhận quyết toán sẽ chấp nhận luôn bản này). */
    private boolean pendingAcceptance;
    /** Phí chờ khách đã tính (các lần chờ đã dừng). */
    private BigDecimal waitFee;
    /** Cọc theo báo giá (depositRequired). */
    private BigDecimal depositAmount;
    /** finalAmount + waitFee − depositAmount. */
    private BigDecimal amountDue;
    private FieldStage fieldStage;
    /** Leader đã gửi quyết toán chưa; chưa gửi thì chưa xác nhận được. */
    private boolean sent;
    /** Khách đã từ chối bản quyết toán mới nhất; chờ Leader gửi lại mới xác nhận được. */
    private boolean rejected;
    /** Đồng hồ chờ còn chạy thì chưa xác nhận được (phí chờ chưa chốt). */
    private boolean waitRunning;
    /** Khách đã xác nhận quyết toán chưa. */
    private boolean confirmed;
    private LocalDateTime handoverConfirmedAt;
}
