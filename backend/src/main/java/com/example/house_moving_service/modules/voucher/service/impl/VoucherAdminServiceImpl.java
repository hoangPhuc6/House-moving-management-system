package com.example.house_moving_service.modules.voucher.service.impl;

import com.example.house_moving_service.common.dto.PageResponse;
import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.identity.entity.User;
import com.example.house_moving_service.modules.voucher.dto.request.SaveVoucherRequest;
import com.example.house_moving_service.modules.voucher.dto.request.VoucherFilterRequest;
import com.example.house_moving_service.modules.voucher.dto.response.VoucherResponse;
import com.example.house_moving_service.modules.voucher.entity.Voucher;
import com.example.house_moving_service.modules.voucher.enums.DiscountType;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository;
import com.example.house_moving_service.modules.voucher.repository.VoucherRepository.VoucherUsageCount;
import com.example.house_moving_service.modules.voucher.repository.specification.VoucherSpecification;
import com.example.house_moving_service.modules.voucher.service.VoucherAdminService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class VoucherAdminServiceImpl implements VoucherAdminService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]{3,30}$");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final VoucherRepository voucherRepository;
    private final EntityManager entityManager;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<VoucherResponse> search(VoucherFilterRequest filter, Pageable pageable) {
        Page<Voucher> page = voucherRepository.findAll(
                VoucherSpecification.filter(filter, LocalDateTime.now(clock)), pageable);
        Map<Integer, Long> used = usedCounts(page.getContent());
        return PageResponse.from(page.map(v -> VoucherResponse.of(v, used.getOrDefault(v.getId(), 0L))));
    }

    @Override
    @Transactional(readOnly = true)
    public VoucherResponse getById(Integer id) {
        Voucher voucher = find(id);
        return VoucherResponse.of(voucher, voucherRepository.countUsed(id));
    }

    @Override
    @Transactional
    public VoucherResponse create(SaveVoucherRequest request, Long actorUserId) {
        String code = normalizeCode(request.getCode());
        validate(request, code);
        if (voucherRepository.existsByCode(code)) {
            throw new AppException(ErrorCode.ERR_VOUCHER_CODE_DUPLICATE, code);
        }

        Voucher voucher = Voucher.builder()
                .code(code)
                .createdBy(actorUserId == null ? null : entityManager.getReference(User.class, actorUserId))
                .build();
        applyAll(voucher, request, code);
        voucher = voucherRepository.save(voucher);
        log.info("Voucher {} created by user id {}", code, actorUserId);
        return VoucherResponse.of(voucher, 0L);
    }

    @Override
    @Transactional
    public VoucherResponse update(Integer id, SaveVoucherRequest request) {
        Voucher voucher = find(id);
        String code = normalizeCode(request.getCode());
        validate(request, code);

        long used = voucherRepository.countUsed(id);
        if (used > 0) {
            List<String> changed = lockedFieldsChanged(voucher, request, code);
            if (!changed.isEmpty()) {
                throw new AppException(ErrorCode.ERR_VOUCHER_FIELDS_LOCKED, used, String.join(", ", changed));
            }
            if (request.getUsageLimitTotal() != null && request.getUsageLimitTotal() < used) {
                throw new AppException(ErrorCode.ERR_VOUCHER_INVALID,
                        "giới hạn tổng lượt không được nhỏ hơn số lượt đã dùng (" + used + ")");
            }
        } else if (!code.equals(voucher.getCode()) && voucherRepository.existsByCodeAndIdNot(code, id)) {
            throw new AppException(ErrorCode.ERR_VOUCHER_CODE_DUPLICATE, code);
        }

        applyAll(voucher, request, code);
        // Flush để updated_at trong response là giá trị mới
        voucher = voucherRepository.saveAndFlush(voucher);
        log.info("Voucher {} updated", code);
        return VoucherResponse.of(voucher, used);
    }

    @Override
    @Transactional
    public VoucherResponse setActive(Integer id, boolean active) {
        Voucher voucher = find(id);
        voucher.setIsActive(active);
        voucher = voucherRepository.saveAndFlush(voucher);
        log.info("Voucher {} set active = {}", voucher.getCode(), active);
        return VoucherResponse.of(voucher, voucherRepository.countUsed(id));
    }

    private Voucher find(Integer id) {
        return voucherRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.ERR_VOUCHER_ID_NOT_FOUND, id));
    }

    private Map<Integer, Long> usedCounts(List<Voucher> vouchers) {
        if (vouchers.isEmpty()) {
            return Map.of();
        }
        List<Integer> ids = vouchers.stream().map(Voucher::getId).toList();
        return voucherRepository.countUsedByVoucherIds(ids).stream()
                .collect(Collectors.toMap(VoucherUsageCount::getVoucherId, VoucherUsageCount::getUsed));
    }

    private static String normalizeCode(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    // Ràng buộc giữa các trường; ràng buộc từng trường đã kiểm bằng annotation trên request
    private static void validate(SaveVoucherRequest request, String code) {
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new AppException(ErrorCode.ERR_VOUCHER_INVALID,
                    "mã dài 3–30 ký tự, chỉ gồm chữ, số, '-' và '_'");
        }
        if (request.getDiscountType() == DiscountType.PERCENTAGE) {
            BigDecimal value = request.getDiscountValue();
            if (value.compareTo(BigDecimal.ONE) < 0 || value.compareTo(HUNDRED) > 0) {
                throw new AppException(ErrorCode.ERR_VOUCHER_INVALID, "giảm theo phần trăm phải từ 1 đến 100");
            }
        } else if (request.getMaxDiscountAmount() != null) {
            throw new AppException(ErrorCode.ERR_VOUCHER_INVALID, "trần giảm chỉ dùng cho giảm theo phần trăm");
        }
        if (!request.getEndsAt().isAfter(request.getStartsAt())) {
            throw new AppException(ErrorCode.ERR_VOUCHER_INVALID, "ngày kết thúc phải sau ngày bắt đầu");
        }
        if (request.getUsageLimitTotal() != null
                && request.getUsageLimitTotal() < perCustomerLimit(request)) {
            throw new AppException(ErrorCode.ERR_VOUCHER_INVALID,
                    "giới hạn tổng lượt không được nhỏ hơn giới hạn lượt mỗi khách");
        }
    }

    // Trường bị khóa khi voucher đã có lượt dùng; trả tên các trường request đổi khác giá trị hiện tại
    private static List<String> lockedFieldsChanged(Voucher voucher, SaveVoucherRequest request, String code) {
        List<String> changed = new ArrayList<>();
        if (!code.equals(voucher.getCode())) {
            changed.add("mã");
        }
        if (request.getDiscountType() != voucher.getDiscountType()) {
            changed.add("kiểu giảm");
        }
        if (!sameAmount(request.getDiscountValue(), voucher.getDiscountValue())) {
            changed.add("mức giảm");
        }
        if (!sameAmount(request.getMaxDiscountAmount(), voucher.getMaxDiscountAmount())) {
            changed.add("trần giảm");
        }
        if (!sameAmount(minOrderValue(request), voucher.getMinOrderValue())) {
            changed.add("giá trị đơn tối thiểu");
        }
        if (request.getServiceMode() != voucher.getServiceMode()) {
            changed.add("gói áp dụng");
        }
        if (!Objects.equals(request.getStartsAt(), voucher.getStartsAt())) {
            changed.add("ngày bắt đầu");
        }
        return changed;
    }

    private static void applyAll(Voucher voucher, SaveVoucherRequest request, String code) {
        voucher.setCode(code);
        voucher.setName(request.getName().trim());
        voucher.setDescription(request.getDescription() == null || request.getDescription().isBlank()
                ? null : request.getDescription().trim());
        voucher.setDiscountType(request.getDiscountType());
        voucher.setDiscountValue(request.getDiscountValue());
        voucher.setMaxDiscountAmount(request.getMaxDiscountAmount());
        voucher.setMinOrderValue(minOrderValue(request));
        voucher.setServiceMode(request.getServiceMode());
        voucher.setStartsAt(request.getStartsAt());
        voucher.setEndsAt(request.getEndsAt());
        voucher.setUsageLimitTotal(request.getUsageLimitTotal());
        voucher.setUsageLimitPerCustomer(perCustomerLimit(request));
    }

    private static BigDecimal minOrderValue(SaveVoucherRequest request) {
        return request.getMinOrderValue() == null ? BigDecimal.ZERO : request.getMinOrderValue();
    }

    private static int perCustomerLimit(SaveVoucherRequest request) {
        return request.getUsageLimitPerCustomer() == null ? 1 : request.getUsageLimitPerCustomer();
    }

    // So số tiền không phụ thuộc scale (50000 và 50000.00 là một)
    private static boolean sameAmount(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.compareTo(b) == 0;
    }
}
