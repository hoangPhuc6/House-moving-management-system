package com.example.house_moving_service.modules.identity.service;

import com.example.house_moving_service.modules.identity.dto.response.StaffSummary;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.enums.StaffSkill;
import com.example.house_moving_service.modules.identity.enums.StaffWorkStatus;
import com.example.house_moving_service.modules.identity.repository.StaffRepository;
import com.example.house_moving_service.modules.identity.service.impl.StaffLookupServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffLookupServiceTest {

    @Mock
    private StaffRepository staffRepository;

    @InjectMocks
    private StaffLookupServiceImpl staffLookupService;

    // Schema v4: staff.id khác users.id (ở đây staff.id = userId + 100 để bắt lỗi lẫn hai khóa)
    private Staff staff(Long userId, String name) {
        User user = User.builder().id(userId).email("staff" + userId + "@moveflow.vn").build();
        return Staff.builder()
                .id(userId + 100)
                .userId(userId)
                .user(user)
                .staffCode("NV-00" + userId)
                .fullName(name)
                .workStatus(StaffWorkStatus.ACTIVE)
                .skills(new HashSet<>(Set.of(StaffSkill.LOAD, StaffSkill.DRIVE)))
                .build();
    }

    @Test
    @DisplayName("findSummary: tra theo users.id, trả đủ userId và staffId")
    void testFindSummary_Success() {
        when(staffRepository.findByUserId(3L)).thenReturn(Optional.of(staff(3L, "Trần Văn Hùng")));

        Optional<StaffSummary> summary = staffLookupService.findSummary(3L);

        assertThat(summary).contains(StaffSummary.builder()
                .userId(3L)
                .staffId(103L)
                .staffCode("NV-003")
                .fullName("Trần Văn Hùng")
                .email("staff3@moveflow.vn")
                .workStatus("ACTIVE")
                .skills(List.of(StaffSkill.DRIVE, StaffSkill.LOAD))
                .build());
    }

    @Test
    @DisplayName("findSummary: không có hồ sơ staff hoặc id null → rỗng")
    void testFindSummary_NotFound() {
        when(staffRepository.findByUserId(999L)).thenReturn(Optional.empty());

        assertThat(staffLookupService.findSummary(999L)).isEmpty();
        assertThat(staffLookupService.findSummary(null)).isEmpty();
    }

    @Test
    @DisplayName("findActiveByRole: map mọi nhân viên repository trả về")
    void testFindActiveByRole_Success() {
        when(staffRepository.findAllActiveByRole(RoleCode.STAFF))
                .thenReturn(List.of(staff(3L, "Trần Văn Hùng"), staff(4L, "Nguyễn Đức Thịnh")));

        List<StaffSummary> result = staffLookupService.findActiveByRole(RoleCode.STAFF);

        assertThat(result).extracting(StaffSummary::userId).containsExactly(3L, 4L);
        assertThat(result).extracting(StaffSummary::staffId).containsExactly(103L, 104L);
    }

    @Test
    @DisplayName("isActiveStaffWithRole: gọi repository theo users.id, đầu vào null thì không truy vấn")
    void testIsActiveStaffWithRole() {
        when(staffRepository.existsActiveByUserIdAndRole(3L, RoleCode.STAFF)).thenReturn(true);

        assertThat(staffLookupService.isActiveStaffWithRole(3L, RoleCode.STAFF)).isTrue();
        assertThat(staffLookupService.isActiveStaffWithRole(null, RoleCode.STAFF)).isFalse();
        assertThat(staffLookupService.isActiveStaffWithRole(3L, null)).isFalse();
        verify(staffRepository, times(1)).existsActiveByUserIdAndRole(any(), any());
    }

    @Test
    @DisplayName("getReference: đổi users.id sang staff.id rồi lấy proxy theo staff.id")
    void testGetReference() {
        Staff found = staff(3L, "Trần Văn Hùng");
        Staff proxy = Staff.builder().id(103L).build();
        when(staffRepository.findByUserId(3L)).thenReturn(Optional.of(found));
        when(staffRepository.getReferenceById(103L)).thenReturn(proxy);

        assertThat(staffLookupService.getReference(3L)).isSameAs(proxy);
    }

    @Test
    @DisplayName("getReference: tài khoản không có hồ sơ staff → IllegalArgumentException")
    void testGetReference_NoStaffProfile() {
        when(staffRepository.findByUserId(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> staffLookupService.getReference(5L)).isInstanceOf(IllegalArgumentException.class);
    }
}
