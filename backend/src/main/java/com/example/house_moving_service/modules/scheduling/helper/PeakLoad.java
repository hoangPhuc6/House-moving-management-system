package com.example.house_moving_service.modules.scheduling.helper;

import java.time.LocalDateTime;
import java.util.Collection;

/** Số xe (hoặc người) bị giữ cùng một lúc nhiều nhất. Hàm thuần, không đọc DB. */
public final class PeakLoad {

    /** Giữ amount xe / người trong [start, end). */
    public record Hold(LocalDateTime start, LocalDateTime end, int amount) {

        public boolean overlaps(LocalDateTime from, LocalDateTime to) {
            return start.isBefore(to) && end.isAfter(from);
        }
    }

    private PeakLoad() {
    }

    /** Đỉnh trong [from, to). Đỉnh luôn rơi vào lúc bắt đầu của một lượt giữ, hoặc đầu khung. */
    public static int peak(Collection<Hold> holds, LocalDateTime from, LocalDateTime to) {
        int max = 0;
        for (Hold h : holds) {
            if (h.overlaps(from, to)) {
                LocalDateTime at = h.start().isAfter(from) ? h.start() : from;
                int sum = holds.stream().filter(x -> !x.start().isAfter(at) && x.end().isAfter(at)).mapToInt(Hold::amount).sum();
                max = Math.max(max, sum);
            }
        }
        return max;
    }
}
