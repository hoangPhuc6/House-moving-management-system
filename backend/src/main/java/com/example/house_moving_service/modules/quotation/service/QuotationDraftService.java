package com.example.house_moving_service.modules.quotation.service;

import com.example.house_moving_service.modules.quotation.dto.request.DraftItemCommand;
import com.example.house_moving_service.modules.quotation.dto.request.DraftItemSeed;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationDraftDto;
import com.example.house_moving_service.modules.quotation.dto.response.QuotationItemDto;

import java.util.List;
import java.util.Optional;

/**
 * Thao tác trên báo giá dành cho phần khảo sát (M4): hết hạn báo giá đang chờ khi khảo sát lại / khảo sát thất bại /
 * hủy đơn, và kiểm đơn đã có báo giá được chấp nhận chưa.
 *
 * <p>Schema mới không còn bản nháp báo giá: đồ đạc nằm ở survey_items (M4), quotation_items chỉ còn dòng tiền.
 * Các hàm bản nháp còn giữ chữ ký để phần khảo sát cũ biên dịch được, xóa khi M4 bản mới merge (M4 đã thôi gọi).
 * Không kiểm tra "ai được làm": module gọi tự kiểm tra trước khi gọi.
 */
public interface QuotationDraftService {

    /** Bản SENT của đơn → EXPIRED (khảo sát lại, hủy đơn). Không có thì không làm gì. */
    void expireOpenQuotations(Integer bookingId, String reason);

    /**
     * Không còn bản nháp: làm giống {@link #expireOpenQuotations}.
     *
     * @deprecated Gọi {@link #expireOpenQuotations}; xóa khi M4 thôi gọi.
     */
    @Deprecated
    void expireDraft(Integer bookingId, String reason);

    /** Đơn có bản ACCEPTED (M4 chặn khảo sát lại, lỗi 6004). */
    boolean hasAcceptedQuotation(Integer bookingId);

    // ---------- Bản nháp cũ: không còn trong schema mới, xóa sau khi M4 merge ----------

    /**
     * @deprecated Không còn bản nháp; luôn ném ERR_QUOTATION_NOT_EDITABLE (6002). Đồ đạc ghi vào survey_items (M4).
     */
    @Deprecated(forRemoval = true)
    QuotationDraftDto openDraftForSurvey(Integer bookingId, Integer surveyId, Long actorUserId,
                                         List<DraftItemSeed> seedFromBookingItems);

    /** @deprecated Không còn bản nháp; luôn trả empty. */
    @Deprecated(forRemoval = true)
    Optional<QuotationDraftDto> findCurrentDraft(Integer bookingId);

    /**
     * Mọi version của booking, mới nhất trước.
     *
     * @deprecated Dùng API báo giá (QuoteService.getQuotations).
     */
    @Deprecated(forRemoval = true)
    List<QuotationDraftDto> findHistory(Integer bookingId);

    /** @deprecated Dòng báo giá giờ là dòng tiền, không còn đồ đạc; xóa sau khi M4 merge. */
    @Deprecated(forRemoval = true)
    List<QuotationItemDto> listItems(Integer quotationId);

    /** @deprecated Không còn bản nháp; luôn ném ERR_QUOTATION_NOT_EDITABLE (6002). */
    @Deprecated(forRemoval = true)
    QuotationItemDto addItem(Integer quotationId, DraftItemCommand command);

    /** @deprecated Không còn bản nháp; luôn ném ERR_QUOTATION_NOT_EDITABLE (6002). */
    @Deprecated(forRemoval = true)
    QuotationItemDto updateItem(Integer quotationId, Integer itemId, DraftItemCommand command);

    /** @deprecated Không còn bản nháp; luôn ném ERR_QUOTATION_NOT_EDITABLE (6002). */
    @Deprecated(forRemoval = true)
    void deleteItem(Integer quotationId, Integer itemId);

    /** @deprecated Đếm dòng tiền của báo giá; xóa sau khi M4 merge. */
    @Deprecated(forRemoval = true)
    long countItems(Integer quotationId);
}
