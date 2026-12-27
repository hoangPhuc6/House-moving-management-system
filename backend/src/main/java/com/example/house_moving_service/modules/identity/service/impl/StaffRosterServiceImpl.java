package com.example.house_moving_service.modules.identity.service.impl;

import com.example.house_moving_service.modules.identity.dto.response.StaffRosterEntry;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.enums.StaffWorkStatus;
import com.example.house_moving_service.modules.identity.repository.StaffRepository;
import com.example.house_moving_service.modules.identity.service.StaffRosterService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StaffRosterServiceImpl implements StaffRosterService {

    private final StaffRepository staffRepository;

    @Override
    @Transactional(readOnly = true)
    public List<StaffRosterEntry> findAll() {
        return staffRepository.findAll(Sort.by("staffCode", "id")).stream().map(StaffRosterServiceImpl::toEntry).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StaffRosterEntry> findById(Long staffId) {
        return staffRepository.findById(staffId).map(StaffRosterServiceImpl::toEntry);
    }

    @Override
    public Staff getReference(Long staffId) {
        return staffRepository.getReferenceById(staffId);
    }

    private static StaffRosterEntry toEntry(Staff staff) {
        return new StaffRosterEntry(staff.getId(), staff.getStaffCode(), staff.getFullName(), staff.getHireDate(),
                staff.getWorkStatus() == StaffWorkStatus.ACTIVE, staff.jobRole());
    }
}
