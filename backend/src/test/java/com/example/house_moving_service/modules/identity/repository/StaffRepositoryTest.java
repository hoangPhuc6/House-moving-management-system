package com.example.house_moving_service.modules.identity.repository;

import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.enums.StaffSkill;
import com.example.house_moving_service.modules.identity.enums.StaffWorkStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Chạy trên DB thật với dữ liệu V2__seed.sql (schema v4: staff có id riêng, user_id là khóa ngoại). */
@SpringBootTest
@Transactional
class StaffRepositoryTest {

    @Autowired
    private StaffRepository staffRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    private Long hungUserId;
    private Long thinhUserId;
    private Long coordinatorUserId;

    @BeforeEach
    void setUp() {
        hungUserId = userRepository.findByEmail("hung.tv@moveflow.vn").orElseThrow().getId();
        thinhUserId = userRepository.findByEmail("thinh.nd@moveflow.vn").orElseThrow().getId();
        coordinatorUserId = userRepository.findByEmail("chau.lm@moveflow.vn").orElseThrow().getId();
    }

    @Test
    @DisplayName("findByUserId: hồ sơ seed có staff.id riêng, user_id đúng tài khoản")
    void testFindByUserId_Seed() {
        Staff hung = staffRepository.findByUserId(hungUserId).orElseThrow();

        assertThat(hung.getUserId()).isEqualTo(hungUserId);
        assertThat(hung.getStaffCode()).isEqualTo("NV-014");
        assertThat(hung.getWorkStatus()).isEqualTo(StaffWorkStatus.ACTIVE);
    }

    @Test
    @DisplayName("existsActiveByUserIdAndRole: STAFF seed hợp lệ với role STAFF")
    void testExistsActive_SeedStaff_True() {
        assertThat(staffRepository.existsActiveByUserIdAndRole(hungUserId, RoleCode.STAFF)).isTrue();
    }

    @Test
    @DisplayName("existsActiveByUserIdAndRole: Điều phối có hồ sơ để tính lương nhưng không phải nhân viên vận chuyển")
    void testExistsActive_Coordinator_NotStaffRole() {
        assertThat(staffRepository.existsActiveByUserIdAndRole(coordinatorUserId, RoleCode.STAFF)).isFalse();
        assertThat(staffRepository.existsActiveByUserIdAndRole(coordinatorUserId, RoleCode.COORDINATOR)).isTrue();
    }

    @Test
    @DisplayName("existsActiveByUserIdAndRole: hồ sơ RESIGNED bị loại")
    void testExistsActive_Resigned_False() {
        Long userId = createStaff("staff-resigned@test.vn", true, StaffWorkStatus.RESIGNED);

        assertThat(staffRepository.existsActiveByUserIdAndRole(userId, RoleCode.STAFF)).isFalse();
    }

    @Test
    @DisplayName("existsActiveByUserIdAndRole: tài khoản bị khóa bị loại")
    void testExistsActive_LockedAccount_False() {
        Long userId = createStaff("staff-locked@test.vn", false, StaffWorkStatus.ACTIVE);

        assertThat(staffRepository.existsActiveByUserIdAndRole(userId, RoleCode.STAFF)).isFalse();
    }

    @Test
    @DisplayName("existsActiveByUserIdAndRole: khách hoặc id không tồn tại → false")
    void testExistsActive_NotStaff_False() {
        Long customerUserId = userRepository.findByEmail("lan.nguyen@gmail.com").orElseThrow().getId();

        assertThat(staffRepository.existsActiveByUserIdAndRole(customerUserId, RoleCode.STAFF)).isFalse();
        assertThat(staffRepository.existsActiveByUserIdAndRole(-1L, RoleCode.STAFF)).isFalse();
    }

    @Test
    @DisplayName("findAllActiveByRole: chỉ trả STAFF hợp lệ, loại người bị khóa / nghỉ việc")
    void testFindAllActiveByRole_Staff() {
        Long resignedId = createStaff("staff-resigned@test.vn", true, StaffWorkStatus.RESIGNED);
        Long lockedId = createStaff("staff-locked@test.vn", false, StaffWorkStatus.ACTIVE);

        List<Long> userIds = staffRepository.findAllActiveByRole(RoleCode.STAFF).stream()
                .map(Staff::getUserId)
                .toList();

        assertThat(userIds).contains(hungUserId, thinhUserId);
        assertThat(userIds).doesNotContain(coordinatorUserId, resignedId, lockedId);
    }

    @Test
    @DisplayName("findAllActiveByRole: kèm kỹ năng, mỗi người một dòng dù có nhiều kỹ năng")
    void testFindAllActiveByRole_WithSkills() {
        Long khoiUserId = userRepository.findByEmail("khoi.pm@moveflow.vn").orElseThrow().getId();

        List<Staff> staff = staffRepository.findAllActiveByRole(RoleCode.STAFF);

        assertThat(staff).extracting(Staff::getUserId).doesNotHaveDuplicates();
        assertThat(staff).filteredOn(s -> s.getUserId().equals(khoiUserId)).singleElement()
                .satisfies(s -> assertThat(s.getSkills()).containsExactlyInAnyOrder(StaffSkill.LOAD, StaffSkill.ASSEMBLY));
    }

    private Long createStaff(String email, boolean accountActive, StaffWorkStatus workStatus) {
        Role staffRole = roleRepository.findByCode(RoleCode.STAFF).orElseThrow();
        User user = User.builder()
                .email(email)
                .password("not-used")
                .fullName("Nhân viên test " + email)
                .isActive(accountActive)
                .build();
        user.getRoles().add(staffRole);
        user = userRepository.save(user);

        staffRepository.save(Staff.builder()
                .userId(user.getId())
                .staffCode("TST-" + user.getId())
                .fullName("Nhân viên test " + email)
                .workStatus(workStatus)
                .build());
        return user.getId();
    }
}
