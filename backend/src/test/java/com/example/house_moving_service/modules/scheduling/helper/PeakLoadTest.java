package com.example.house_moving_service.modules.scheduling.helper;

import com.example.house_moving_service.modules.scheduling.helper.PeakLoad.Hold;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PeakLoadTest {

    private static LocalDateTime at(int hour) {
        return LocalDateTime.of(2030, 3, 1, hour, 0);
    }

    private static int peak(int from, int to, Hold... holds) {
        return PeakLoad.peak(List.of(holds), at(from), at(to));
    }

    @Test
    @DisplayName("Hai đơn nối giờ nhau dùng chung được một xe; giao nhau thì cộng")
    void backToBackShares_OverlapAdds() {
        assertThat(peak(8, 12, new Hold(at(8), at(10), 1), new Hold(at(10), at(12), 1))).isEqualTo(1);
        assertThat(peak(8, 12, new Hold(at(8), at(11), 1), new Hold(at(10), at(12), 2))).isEqualTo(3);
    }

    @Test
    @DisplayName("Chỉ xét trong khung: chạm biên không tính, bắt đầu trước khung vẫn tính")
    void windowEdges() {
        assertThat(peak(10, 12, new Hold(at(8), at(10), 1), new Hold(at(12), at(14), 1))).isZero();
        assertThat(peak(10, 12, new Hold(at(6), at(20), 2))).isEqualTo(2);
        // Hai lượt chỉ giao nhau ở ngoài khung
        assertThat(peak(10, 12, new Hold(at(6), at(9), 1), new Hold(at(8), at(11), 1))).isEqualTo(1);
        assertThat(peak(8, 12)).isZero();
    }
}
