package com.example.house_moving_service.modules.inventory.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.inventory.dto.request.MaterialSlipReturnLineRequest;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlip;
import com.example.house_moving_service.modules.inventory.entity.MaterialSlipLine;
import com.example.house_moving_service.modules.inventory.enums.InventoryItemKind;
import com.example.house_moving_service.modules.inventory.enums.MaterialSlipStatus;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Kiểm tra dùng chung cho phiếu vật tư (khai trả của Leader, kiểm nhận của Admin). */
final class MaterialSlipChecks {

    // Nhãn từng bước trong ghi chú phiếu
    static final String TAG_CREATED = "LAP_PHIEU";
    static final String TAG_LINES_UPDATED = "SUA_DONG";
    static final String TAG_ADDITIONAL_ISSUE = "XUAT_THEM";
    static final String TAG_LEADER_RETURN = "LEADER_TRA";
    static final String TAG_CONFIRM_RETURN = "KIEM_NHAN";

    private static final DateTimeFormatter NOTE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private MaterialSlipChecks() {
    }

    static void requireStatus(MaterialSlip slip, MaterialSlipStatus expected) {
        if (slip.getStatus() != expected) {
            throw new AppException(ErrorCode.ERR_SLIP_INVALID_STATUS,
                    "phiếu đang " + slip.getStatus() + ", cần " + expected);
        }
    }

    /**
     * Ghi returned cho mọi dòng của phiếu. Request phải có đủ mọi dòng, không trùng, 0 ≤ returned ≤ issued. Kiểm hết
     * rồi mới ghi: một dòng sai thì không dòng nào đổi.
     */
    static void applyReturned(MaterialSlip slip, List<MaterialSlipReturnLineRequest> requested) {
        Map<Integer, MaterialSlipLine> linesById = new HashMap<>();
        for (MaterialSlipLine line : slip.getLines()) {
            linesById.put(line.getId(), line);
        }
        Set<Integer> seen = new HashSet<>();
        for (MaterialSlipReturnLineRequest req : requested) {
            if (!seen.add(req.getLineId())) {
                throw new AppException(ErrorCode.ERR_SLIP_RETURN_MISMATCH,
                        "dòng " + req.getLineId() + " bị trùng trong request");
            }
            MaterialSlipLine line = linesById.get(req.getLineId());
            if (line == null) {
                throw new AppException(ErrorCode.ERR_SLIP_RETURN_MISMATCH,
                        "dòng " + req.getLineId() + " không thuộc phiếu " + slip.getId());
            }
            Integer returned = req.getReturned();
            if (returned == null || returned < 0 || returned > line.getIssued()) {
                throw new AppException(ErrorCode.ERR_SLIP_RETURN_MISMATCH,
                        "dòng " + line.getId() + ": số trả phải từ 0 đến " + line.getIssued());
            }
        }
        if (!seen.containsAll(linesById.keySet())) {
            throw new AppException(ErrorCode.ERR_SLIP_RETURN_MISMATCH, "phải khai số trả cho đủ mọi dòng của phiếu");
        }
        for (MaterialSlipReturnLineRequest req : requested) {
            linesById.get(req.getLineId()).setReturned(req.getReturned());
        }
    }

    /** Mọi dòng đã có số trả. */
    static void requireAllDeclared(MaterialSlip slip) {
        for (MaterialSlipLine line : slip.getLines()) {
            if (line.getReturned() == null) {
                throw new AppException(ErrorCode.ERR_SLIP_RETURN_MISMATCH,
                        "dòng " + line.getId() + " chưa có số trả");
            }
        }
    }

    /** Dòng dụng cụ bị hư / mất: đã có số trả và returned &lt; issued. */
    static boolean isToolLost(MaterialSlipLine line) {
        return line.getItem().getKind() == InventoryItemKind.TOOL
                && line.getReturned() != null && line.getReturned() < line.getIssued();
    }

    /**
     * Biên bản hư / mất dụng cụ phải đi cùng chính lần khai / kiểm này (reportNote của request), không lấy ghi chú cũ
     * của phiếu (ghi chú lúc lập phiếu không phải biên bản).
     */
    static void requireLossReport(boolean toolLost, String reportNote) {
        if (toolLost && reportNote == null) {
            throw new AppException(ErrorCode.ERR_SLIP_RETURN_MISMATCH,
                    "dụng cụ hư / mất phải có biên bản (note)");
        }
    }

    /**
     * Nối một dòng vào ghi chú phiếu, không ghi đè: "[yyyy-MM-dd HH:mm][TAG][user#id] nội dung" (cùng kiểu
     * MovingSchedule.appendNote). content trống thì không làm gì.
     */
    static void appendNote(MaterialSlip slip, String tag, Long actorUserId, String content, LocalDateTime at) {
        String text = trimToNull(content);
        if (text == null) {
            return;
        }
        String actor = actorUserId != null ? "user#" + actorUserId : "system";
        String line = "[" + at.format(NOTE_TIME_FORMAT) + "][" + tag + "][" + actor + "] " + text;
        String current = slip.getNote();
        slip.setNote(current == null || current.isBlank() ? line : current + '\n' + line);
    }

    static String trimToNull(String value) {
        return InventoryRequestChecks.trimToNull(value);
    }
}
