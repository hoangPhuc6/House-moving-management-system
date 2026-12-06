package com.example.house_moving_service.modules.identity.repository;

import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.StaffWorkStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy trên DB thật với dữ liệu V2__seed.sql: staff có id riêng, user_id là khóa ngoại (schema v4).
 * Các test lọc theo vai trò (existsActiveByUserIdAndRole, findAllActiveByRole) viết ở P-03 khi RoleCode đổi sang
 * COORDINATOR / STAFF cho khớp bảng roles.
 */
@SpringBootTest
@Transactional
class StaffRepositoryTest {

    @Autowired
    private StaffRepository staffRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("findByUserId: hồ sơ seed đọc đúng theo tài khoản, work_status map sang enum")
    void testFindByUserId_Seed() {
        Long hungUserId = userRepository.findByEmail("hung.tv@moveflow.vn").orElseThrow().getId();

        Staff hung = staffRepository.findByUserId(hungUserId).orElseThrow();

        assertThat(hung.getUserId()).isEqualTo(hungUserId);
        assertThat(hung.getStaffCode()).isEqualTo("NV-014");
        assertThat(hung.getFullName()).isEqualTo("Trần Văn Hùng");
        assertThat(hung.getWorkStatus()).isEqualTo(StaffWorkStatus.ACTIVE);
    }

    @Test
    @DisplayName("findByUserId: tài khoản không có hồ sơ staff (Điều phối) → rỗng")
    void testFindByUserId_NoStaffProfile() {
        Long coordinatorUserId = userRepository.findByEmail("chau.lm@moveflow.vn").orElseThrow().getId();

        assertThat(staffRepository.findByUserId(coordinatorUserId)).isEmpty();
    }

    @Test
    @DisplayName("Lưu hồ sơ mới: staff.id tự tăng riêng, user_id trỏ đúng tài khoản")
    void testSave_OwnIdAndUserId() {
        User user = userRepository.save(User.builder()
                .email("staff-new@test.vn")
                .password("not-used")
                .fullName("Nhân viên mới")
                .isActive(true)
                .build());

        Staff saved = staffRepository.saveAndFlush(Staff.builder()
                .userId(user.getId())
                .staffCode("TST-" + user.getId())
                .fullName("Nhân viên mới")
                .workStatus(StaffWorkStatus.RESIGNED)
                .build());
        entityManager.clear();

        Staff reloaded = staffRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(reloaded.getId()).isEqualTo(saved.getId());
        assertThat(reloaded.getUserId()).isEqualTo(user.getId());
        assertThat(reloaded.getWorkStatus()).isEqualTo(StaffWorkStatus.RESIGNED);
        assertThat(reloaded.getUser().getEmail()).isEqualTo("staff-new@test.vn");
    }
}
