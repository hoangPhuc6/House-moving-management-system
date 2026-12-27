package com.example.house_moving_service.modules.identity.service.impl;

import com.example.house_moving_service.modules.identity.dto.response.StaffSummary;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.repository.StaffRepository;
import com.example.house_moving_service.modules.identity.service.StaffLookupService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StaffLookupServiceImpl implements StaffLookupService {

    private final StaffRepository staffRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveStaffWithRole(Long userId, RoleCode role) {
        if (userId == null || role == null) {
            return false;
        }
        return staffRepository.existsActiveByUserIdAndRole(userId, role);
    }

    @Override
    @Transactional(readOnly = true)
    public Staff getReference(Long userId) {
        Long staffId = findStaffId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản #" + userId + " không có hồ sơ nhân viên"));
        return staffRepository.getReferenceById(staffId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findStaffId(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return staffRepository.findByUserId(userId).map(Staff::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StaffSummary> findSummary(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return staffRepository.findByUserId(userId).map(this::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StaffSummary> findActiveByRole(RoleCode role) {
        return staffRepository.findAllActiveByRole(role).stream()
                .map(this::toSummary)
                .toList();
    }

    private StaffSummary toSummary(Staff staff) {
        return StaffSummary.builder()
                .userId(staff.getUserId())
                .staffId(staff.getId())
                .staffCode(staff.getStaffCode())
                .fullName(staff.getFullName())
                .email(staff.getUser() != null ? staff.getUser().getEmail() : null)
                .workStatus(staff.getWorkStatus() != null ? staff.getWorkStatus().name() : null)
                .licenseClass(staff.getLicenseClass())
                .licenseExpiresAt(staff.getLicenseExpiresAt())
                .skills(staff.getSkills().stream().sorted().toList())
                .build();
    }
}
