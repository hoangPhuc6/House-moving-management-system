package com.example.house_moving_service.modules.identity.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.dto.request.CreateUserRequest;
import com.example.house_moving_service.modules.identity.dto.request.StaffProfileRequest;
import com.example.house_moving_service.modules.identity.dto.request.UpdateUserRequest;
import com.example.house_moving_service.modules.identity.dto.request.UserFilterRequest;
import com.example.house_moving_service.modules.identity.dto.response.AdminUserResponse;
import com.example.house_moving_service.modules.identity.dto.response.StaffProfileResponse;
import com.example.house_moving_service.modules.identity.entity.Customer;
import com.example.house_moving_service.modules.identity.entity.Role;
import com.example.house_moving_service.modules.identity.entity.Staff;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.identity.enums.RoleCode;
import com.example.house_moving_service.modules.identity.enums.StaffSkill;
import com.example.house_moving_service.modules.identity.enums.StaffWorkStatus;
import com.example.house_moving_service.modules.identity.repository.CustomerRepository;
import com.example.house_moving_service.modules.identity.repository.RefreshTokenRepository;
import com.example.house_moving_service.modules.identity.repository.RoleRepository;
import com.example.house_moving_service.modules.identity.repository.StaffRepository;
import com.example.house_moving_service.modules.identity.repository.UserRepository;
import com.example.house_moving_service.modules.identity.service.AccountWorkloadGateway;
import com.example.house_moving_service.modules.identity.service.AdminUserService;
import com.example.house_moving_service.modules.identity.service.AuthService;
import com.example.house_moving_service.modules.identity.service.PasswordResetService;
import jakarta.persistence.criteria.JoinType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class AdminUserServiceImpl implements AdminUserService {

    /** Vai trò chính khi tài khoản cũ có nhiều vai trò: quyền cao trước, như nhật ký đơn. */
    private static final List<RoleCode> ROLE_PRIORITY =
            List.of(RoleCode.ADMIN, RoleCode.COORDINATOR, RoleCode.STAFF, RoleCode.CUSTOMER);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final StaffRepository staffRepository;
    private final CustomerRepository customerRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetService passwordResetService;
    private final List<AccountWorkloadGateway> workloadGateways;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> search(UserFilterRequest filter, Pageable pageable) {
        return PageResponse.from(userRepository.findAll(matches(filter), pageable).map(this::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserResponse getById(Long id) {
        return toResponse(userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_USER_NOT_FOUND, id)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminUserResponse create(CreateUserRequest request, Long actorUserId) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new AppException(ErrorCode.ERR_EMAIL_DUPLICATE);
        }
        if (request.getRole() == RoleCode.STAFF && request.getStaffProfile() == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "nhân viên phải có hồ sơ (kỹ năng, bằng lái)");
        }
        User user = User.builder()
                .email(email)
                // Chưa ai biết mật khẩu này: chỉ đăng nhập được sau khi đặt qua liên kết
                .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                .fullName(request.getFullName().trim())
                .phoneNumber(blankToNull(request.getPhoneNumber()))
                .isActive(true)
                .build();
        user.getRoles().add(findRole(request.getRole()));
        user = userRepository.saveAndFlush(user);
        if (request.getRole() == RoleCode.STAFF) {
            Staff staff = newStaff(user);
            staff.setHireDate(request.getHireDate());
            user.setStaff(applyProfile(staff, request.getStaffProfile()));
        } else if (request.getRole() == RoleCode.COORDINATOR) {
            // Điều phối cũng hưởng lương nên có hồ sơ nhân viên, không có kỹ năng và bằng lái
            Staff staff = newStaff(user);
            staff.setHireDate(request.getHireDate());
            user.setStaff(staffRepository.saveAndFlush(staff));
        } else if (request.getRole() == RoleCode.CUSTOMER) {
            user.setCustomer(ensureCustomer(user));
        }
        AdminUserResponse response = toResponse(user);
        response.setSetupLink(passwordResetService.issueSetupLink(user));
        log.info("Admin user id: {} created account id: {} with role {}", actorUserId, user.getId(), request.getRole());
        return response;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminUserResponse update(Long id, UpdateUserRequest request) {
        User user = lock(id);
        user.setFullName(request.getFullName().trim());
        user.setPhoneNumber(blankToNull(request.getPhoneNumber()));
        userRepository.save(user);
        // Hồ sơ nhân viên giữ bản sao họ tên, số điện thoại để hiện trên chuyến
        staffRepository.findByUserId(id).ifPresent(staff -> {
            staff.setFullName(user.getFullName());
            staff.setPhoneNumber(user.getPhoneNumber());
            if (request.getHireDate() != null) {
                staff.setHireDate(request.getHireDate());
            }
            staffRepository.save(staff);
        });
        return toResponse(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminUserResponse changeRole(Long id, RoleCode role, Long actorUserId) {
        requireNotSelf(id, actorUserId, "đổi vai trò của chính mình");
        User user = lock(id);
        if (roleCodes(user).equals(EnumSet.of(role))) {
            return toResponse(user);
        }
        requireNoOpenWork(id);
        user.setRoles(new HashSet<>(List.of(findRole(role))));
        userRepository.saveAndFlush(user);

        Optional<Staff> profile = staffRepository.findByUserId(id);
        if (role == RoleCode.STAFF) {
            Staff staff = profile.orElseGet(() -> newStaff(user));
            staff.setWorkStatus(StaffWorkStatus.ACTIVE);
            if (staff.getSkills().isEmpty()) {
                staff.getSkills().add(StaffSkill.LOAD);
            }
            user.setStaff(staffRepository.saveAndFlush(staff));
        } else if (role == RoleCode.COORDINATOR) {
            Staff staff = profile.orElseGet(() -> newStaff(user));
            staff.setWorkStatus(StaffWorkStatus.ACTIVE);
            user.setStaff(staffRepository.saveAndFlush(staff));
        } else {
            profile.ifPresent(staff -> {
                staff.setWorkStatus(StaffWorkStatus.RESIGNED);
                staffRepository.save(staff);
            });
        }
        if (role == RoleCode.CUSTOMER) {
            user.setCustomer(ensureCustomer(user));
        }
        // Bắt đăng nhập lại để giao diện mở đúng khu vực của vai trò mới
        refreshTokenRepository.revokeAllOfUser(id);
        log.info("Admin user id: {} changed role of user id: {} to {}", actorUserId, id, role);
        return toResponse(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminUserResponse changeActive(Long id, boolean active, Long actorUserId) {
        requireNotSelf(id, actorUserId, "khóa tài khoản của chính mình");
        User user = lock(id);
        user.setIsActive(active);
        userRepository.save(user);
        AdminUserResponse response = toResponse(user);
        if (!active) {
            refreshTokenRepository.revokeAllOfUser(id);
            response.setOpenWork(findOpenWork(id));
        }
        log.info("Admin user id: {} set active = {} for user id: {}", actorUserId, active, id);
        return response;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminUserResponse updateStaffProfile(Long id, StaffProfileRequest request) {
        User user = lock(id);
        if (!roleCodes(user).contains(RoleCode.STAFF)) {
            throw new AppException(ErrorCode.ERR_USER_ACTION_NOT_ALLOWED, "tài khoản này không phải nhân viên");
        }
        Staff staff = staffRepository.findByUserId(id).orElseGet(() -> newStaff(user));
        boolean resigning = request.getWorkStatus() == StaffWorkStatus.RESIGNED
                && staff.getWorkStatus() != StaffWorkStatus.RESIGNED;
        boolean stopsDriving = staff.getSkills().contains(StaffSkill.DRIVE)
                && !request.getSkills().contains(StaffSkill.DRIVE);
        if (resigning || stopsDriving) {
            requireNoOpenWork(id);
        }
        user.setStaff(applyProfile(staff, request));
        return toResponse(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminUserResponse sendPasswordLink(Long id) {
        User user = lock(id);
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new AppException(ErrorCode.ERR_USER_ACTION_NOT_ALLOWED, "tài khoản đang bị khóa");
        }
        AdminUserResponse response = toResponse(user);
        response.setSetupLink(passwordResetService.issueSetupLink(user));
        return response;
    }

    // ---------- Hồ sơ ----------

    private Staff newStaff(User user) {
        // Hai Admin tạo cùng lúc: khóa để không cấp trùng mã
        staffRepository.lockStaffCodeSequence();
        return Staff.builder()
                .userId(user.getId())
                .staffCode(String.format("NV-%03d", staffRepository.findMaxStaffCodeNumber() + 1))
                .fullName(user.getFullName())
                .phoneNumber(user.getPhoneNumber())
                .workStatus(StaffWorkStatus.ACTIVE)
                .build();
    }

    private Staff applyProfile(Staff staff, StaffProfileRequest request) {
        String code = blankToNull(request.getStaffCode());
        if (code != null && !code.equals(staff.getStaffCode())) {
            if (staffRepository.existsByStaffCode(code)) {
                throw new AppException(ErrorCode.ERR_STAFF_CODE_DUPLICATE, code);
            }
            staff.setStaffCode(code);
        }
        String licenseClass = blankToNull(request.getLicenseClass());
        if (request.getSkills().contains(StaffSkill.DRIVE) && licenseClass == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "nhân viên lái xe phải khai hạng và hạn bằng lái");
        }
        if (licenseClass != null && request.getLicenseExpiresAt() == null) {
            throw new AppException(ErrorCode.ERR_INVALID_INPUT, "thiếu ngày hết hạn bằng lái");
        }
        staff.setSkills(new HashSet<>(request.getSkills()));
        staff.setLicenseClass(licenseClass);
        staff.setLicenseExpiresAt(licenseClass != null ? request.getLicenseExpiresAt() : null);
        if (request.getWorkStatus() != null) {
            staff.setWorkStatus(request.getWorkStatus());
        }
        // Giao diện hiện chưa gửi ngày vào làm / ghi chú: trống thì giữ giá trị cũ
        if (request.getHireDate() != null) {
            staff.setHireDate(request.getHireDate());
        }
        if (request.getNote() != null) {
            staff.setNote(blankToNull(request.getNote()));
        }
        return staffRepository.saveAndFlush(staff);
    }

    private Customer ensureCustomer(User user) {
        return customerRepository.findByUserId(user.getId()).orElseGet(() -> {
            Customer customer = customerRepository.saveAndFlush(Customer.builder().userId(user.getId()).build());
            customer.setCustomerCode(AuthService.customerCode(customer.getId()));
            return customerRepository.saveAndFlush(customer);
        });
    }

    // ---------- Kiểm tra ----------

    private User lock(Long id) {
        return userRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_USER_NOT_FOUND, id));
    }

    private Role findRole(RoleCode code) {
        return roleRepository.findByCode(code)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_INVALID_INPUT, "vai trò " + code + " chưa có trong hệ thống"));
    }

    private static void requireNotSelf(Long id, Long actorUserId, String action) {
        if (Objects.equals(id, actorUserId)) {
            throw new AppException(ErrorCode.ERR_USER_ACTION_NOT_ALLOWED, "không thể " + action);
        }
    }

    private List<String> findOpenWork(Long userId) {
        return workloadGateways.stream().flatMap(g -> g.findOpenWork(userId).stream()).toList();
    }

    private void requireNoOpenWork(Long userId) {
        List<String> open = findOpenWork(userId);
        if (!open.isEmpty()) {
            throw new AppException(ErrorCode.ERR_USER_HAS_OPEN_WORK, String.join(", ", open));
        }
    }

    // ---------- Đọc ----------

    private static Specification<User> matches(UserFilterRequest filter) {
        return (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> all = new ArrayList<>();
            if (filter.getKeyword() != null && !filter.getKeyword().isBlank()) {
                String like = "%" + filter.getKeyword().trim().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                var staff = root.join("staff", JoinType.LEFT);
                all.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), like, '\\'),
                        cb.like(cb.lower(root.get("email")), like, '\\'),
                        cb.like(root.get("phoneNumber"), like, '\\'),
                        cb.like(cb.lower(staff.get("staffCode")), like, '\\')));
            }
            if (filter.getRole() != null) {
                var sub = query.subquery(Long.class);
                var u = sub.from(User.class);
                sub.select(u.get("id")).where(cb.equal(u.join("roles").get("code"), filter.getRole()));
                all.add(root.get("id").in(sub));
            }
            if (filter.getIsActive() != null) {
                all.add(cb.equal(root.get("isActive"), filter.getIsActive()));
            }
            return cb.and(all.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }

    private static EnumSet<RoleCode> roleCodes(User user) {
        EnumSet<RoleCode> codes = EnumSet.noneOf(RoleCode.class);
        user.getRoles().forEach(r -> codes.add(r.getCode()));
        return codes;
    }

    private AdminUserResponse toResponse(User user) {
        EnumSet<RoleCode> codes = roleCodes(user);
        Staff staff = user.getStaff();
        return AdminUserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .phoneNumber(user.getPhoneNumber())
                .role(ROLE_PRIORITY.stream().filter(codes::contains).findFirst().orElse(null))
                .roles(ROLE_PRIORITY.stream().filter(codes::contains).toList())
                .isActive(user.getIsActive())
                .emailVerified(user.getEmailVerified())
                .customerCode(user.getCustomer() != null ? user.getCustomer().getCustomerCode() : null)
                .staff(staff == null ? null : StaffProfileResponse.builder()
                        .staffId(staff.getId())
                        .staffCode(staff.getStaffCode())
                        .skills(staff.getSkills().stream().sorted().toList())
                        .licenseClass(staff.getLicenseClass())
                        .licenseExpiresAt(staff.getLicenseExpiresAt())
                        .workStatus(staff.getWorkStatus())
                        .hireDate(staff.getHireDate())
                        .note(staff.getNote())
                        .build())
                .createdAt(user.getCreatedAt())
                .build();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
