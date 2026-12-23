package com.example.house_moving_service.modules.pricing.engine;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook;
import com.example.house_moving_service.modules.pricing.engine.model.PriceBook.ServicePrice;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput;
import com.example.house_moving_service.modules.pricing.engine.model.PricingInput.ServiceItem;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Basis;
import com.example.house_moving_service.modules.pricing.engine.model.PricingResult.Line;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges;
import com.example.house_moving_service.modules.pricing.engine.model.QuoteChanges.QuantityChange;
import com.example.house_moving_service.modules.pricing.engine.model.SystemServiceCode;
import com.example.house_moving_service.modules.pricing.enums.QuoteItemCategory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Lập bản sửa tại điểm đi và bản quyết toán từ bản báo giá trước. Hàm thuần: không đọc DB.
 *
 * <ul>
 *   <li>Giữ nguyên các dòng cũ, kể cả đơn giá: khách đã đồng ý giá đó, Admin đổi bảng giá sau cũng không ảnh hưởng.</li>
 *   <li>Đổi số lượng dòng vật tư, dịch vụ, khoản ngoài bảng giá (tăng hoặc giảm, 0 = bỏ dòng), giữ đơn giá cũ.</li>
 *   <li>Vật tư thực dùng ít hơn báo giá: giảm dòng vật tư cùng dịch vụ xuống số đã dùng.</li>
 *   <li>Giờ chỉ tăng: giờ mới ≤ giờ bản trước thì không đổi (làm ít vẫn tính đủ giờ đã thuê); lớn hơn thì phần lố
 *       làm tròn lên theo block, cộng vào giờ thêm của mỗi người. Bản trước chưa có giờ thêm thì chỉ tính phần vượt số
 *       giờ đã gồm trong giá nhân công.</li>
 *   <li>Số người mới: tính lại dòng nhân công và giờ thêm, giữ đơn giá cũ; không vượt sức chở các xe trên bản trước.</li>
 *   <li>Món thêm tính bằng engine theo bảng giá hiện tại, nối vào cuối.</li>
 *   <li>Giảm giá giữ như bản trước, trừ khi bên gọi truyền cách tính lại theo tổng mới (đơn có voucher);
 *       cọc giữ nguyên số của bản trước.</li>
 * </ul>
 * Không đổi xe (xe đã ở hiện trường): cần thêm chuyến, thêm xe thì nhập khoản ngoài bảng giá có ghi chú.
 * Phí chờ không nằm trong báo giá (xem {@link WaitFeeCalculator}).
 */
public final class QuoteRepricer {

    /** Chỉ các dòng này được đổi số lượng; xe, ngoài vùng, nhân công đổi qua giờ và số người. */
    private static final Set<QuoteItemCategory> QUANTITY_EDITABLE =
            Set.of(QuoteItemCategory.MATERIAL, QuoteItemCategory.SERVICE, QuoteItemCategory.SURCHARGE);

    private QuoteRepricer() {
    }

    public static PricingResult reprice(PricingResult previous, QuoteChanges changes, PriceBook book) {
        return reprice(previous, changes, book, null);
    }

    /**
     * @param discountOf số giảm tính lại theo tổng mới (đơn có voucher, bên gọi tính); null = giữ số giảm bản trước
     */
    public static PricingResult reprice(PricingResult previous, QuoteChanges changes, PriceBook book,
                                        UnaryOperator<BigDecimal> discountOf) {
        Basis basis = previous.basis();
        // Dòng bị bỏ để null cho tới cuối, để vị trí các dòng cũ không đổi khi áp nhiều thay đổi
        List<Line> lines = new ArrayList<>(previous.lines());
        applyQuantityChanges(lines, changes.quantityChanges());
        applyMaterialUsage(lines, changes.materialUsage());

        int workers = changes.workers() == null ? basis.workers() : changes.workers();
        BigDecimal hours = resolveHours(basis.estimatedHours(), changes);
        // Bản trước ngắn hơn số giờ đã gồm trong giá nhân công thì phần tới mốc đó khách đã trả, không tính giờ thêm
        BigDecimal paidHours = hasOvertime(lines, book) ? basis.estimatedHours()
                : basis.estimatedHours().max(book.settings().laborIncludedHours());
        BigDecimal extraHours = hours.compareTo(paidHours) > 0
                ? LaborFeeCalculator.roundUpToBlock(hours.subtract(paidHours), book.settings().overtimeBlockMinutes())
                : BigDecimal.ZERO;
        if (workers != basis.workers()) {
            validateWorkers(workers, lines, book);
        }
        if (workers != basis.workers() || extraHours.signum() > 0) {
            relabor(lines, basis, workers, hours, extraHours, changes, book);
        }

        lines.addAll(additions(changes, book));
        lines.removeIf(Objects::isNull);

        BigDecimal amount = lines.stream().map(Line::lineAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = discountOf == null ? previous.discountAmount()
                : discountOf.apply(amount).setScale(0, RoundingMode.HALF_UP);
        if (discount.signum() < 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, "số tiền giảm không được âm");
        }
        if (discount.compareTo(amount) > 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DISCOUNT_INVALID, "giảm " + NoteFormat.money(discount)
                    + " lớn hơn tổng báo giá " + NoteFormat.money(amount));
        }
        BigDecimal finalAmount = amount.subtract(discount);
        BigDecimal deposit = previous.depositRequired();
        if (deposit.compareTo(finalAmount) > 0) {
            throw new AppException(ErrorCode.ERR_PRICE_DEPOSIT_INVALID, "cọc " + NoteFormat.money(deposit)
                    + " lớn hơn tổng báo giá sau giảm " + NoteFormat.money(finalAmount));
        }

        return PricingResult.builder()
                .lines(lines)
                .amount(amount)
                .discountAmount(discount)
                .finalAmount(finalAmount)
                .depositRequired(deposit)
                .basis(Basis.builder()
                        .distanceKm(basis.distanceKm())
                        .depotToPickupKm(basis.depotToPickupKm())
                        .depotToDropoffKm(basis.depotToDropoffKm())
                        .serviceRadiusKm(basis.serviceRadiusKm())
                        .workers(workers)
                        .estimatedHours(hours)
                        .floorsFrom(basis.floorsFrom())
                        .floorsTo(basis.floorsTo())
                        .alleyFromM(basis.alleyFromM())
                        .alleyToM(basis.alleyToM())
                        .build())
                .build();
    }

    // ---------- Số lượng ----------

    private static void applyQuantityChanges(List<Line> lines, List<QuantityChange> changes) {
        for (QuantityChange change : changes) {
            if (change.lineIndex() < 0 || change.lineIndex() >= lines.size()) {
                throw invalid("không có dòng thứ " + (change.lineIndex() + 1) + " trên bản trước");
            }
            Line line = lines.get(change.lineIndex());
            if (line == null) {
                throw invalid("dòng thứ " + (change.lineIndex() + 1) + " đổi số lượng 2 lần");
            }
            if (!QUANTITY_EDITABLE.contains(line.category())) {
                throw invalid("không đổi số lượng dòng \"" + line.itemName()
                        + "\"; xe, ngoài vùng, nhân công đổi qua số giờ và số người");
            }
            if (change.quantity() == null || change.quantity().signum() < 0) {
                throw invalid("số lượng mới của \"" + line.itemName() + "\" không được âm");
            }
            lines.set(change.lineIndex(), change.quantity().signum() == 0 ? null
                    : withQuantity(line, change.quantity(), line.unitPrice(), line.note()));
        }
    }

    /**
     * Giảm các dòng vật tư của từng dịch vụ xuống tổng số đã dùng, trừ từ dòng cuối (dòng phát sinh trước, dòng gốc sau).
     * Vật tư không có trên báo giá hoặc dùng nhiều hơn báo giá thì không đổi gì.
     */
    private static void applyMaterialUsage(List<Line> lines, List<ServiceItem> usage) {
        for (ServiceItem used : usage) {
            if (used.quantity() == null || used.quantity().signum() < 0) {
                throw invalid("số vật tư đã dùng không được âm");
            }
            BigDecimal quoted = lines.stream().filter(line -> isMaterialOf(line, used.serviceId()))
                    .map(Line::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal unused = quoted.subtract(used.quantity());
            for (int i = lines.size() - 1; i >= 0 && unused.signum() > 0; i--) {
                Line line = lines.get(i);
                if (!isMaterialOf(line, used.serviceId())) {
                    continue;
                }
                BigDecimal cut = unused.min(line.quantity());
                BigDecimal left = line.quantity().subtract(cut);
                lines.set(i, left.signum() == 0 ? null : withQuantity(line, left, line.unitPrice(), line.note()));
                unused = unused.subtract(cut);
            }
        }
    }

    private static boolean isMaterialOf(Line line, Integer serviceId) {
        return line != null && serviceId != null && line.category() == QuoteItemCategory.MATERIAL
                && serviceId.equals(line.serviceId());
    }

    // ---------- Giờ và số người ----------

    private static boolean hasOvertime(List<Line> lines, PriceBook book) {
        return indexOfService(lines, PriceBookLookup.systemService(book, SystemServiceCode.LABOR_OVERTIME).id()) >= 0;
    }

    /** Giờ dùng để tính = max(giờ mới, giờ bản trước); kiểm lý do khi giờ không lấy từ hệ thống. */
    private static BigDecimal resolveHours(BigDecimal previousHours, QuoteChanges changes) {
        BigDecimal hours = changes.hours();
        if (hours == null) {
            return previousHours;
        }
        if (hours.signum() <= 0) {
            throw invalid("số giờ phải lớn hơn 0");
        }
        if (previousHours == null) {
            throw invalid("bản trước thiếu số giờ dự kiến");
        }
        boolean blankReason = changes.hoursReason() == null || changes.hoursReason().isBlank();
        if (blankReason && changes.recordedHours() == null) {
            throw new AppException(ErrorCode.ERR_PRICE_HOURS_REASON_REQUIRED,
                    NoteFormat.number(hours) + "h không lấy từ giờ hệ thống ghi");
        }
        if (blankReason && hours.compareTo(changes.recordedHours()) != 0) {
            throw new AppException(ErrorCode.ERR_PRICE_HOURS_REASON_REQUIRED, NoteFormat.number(hours)
                    + "h khác giờ hệ thống ghi " + NoteFormat.number(changes.recordedHours()) + "h");
        }
        return hours.max(previousHours);
    }

    /** Ít nhất 1 người; không vượt sức chở các xe trên bản trước (dòng VEHICLE). */
    private static void validateWorkers(int workers, List<Line> lines, PriceBook book) {
        if (workers < 1) {
            throw invalid("số người phải từ 1 trở lên");
        }
        int capacity = 0;
        for (Line line : lines) {
            if (line == null || line.category() != QuoteItemCategory.VEHICLE) {
                continue;
            }
            Integer maxWorkers = PriceBookLookup.vehicleType(book, line.vehicleTypeId()).maxWorkers();
            if (maxWorkers == null) {
                return;
            }
            capacity += maxWorkers * line.quantity().intValue();
        }
        if (capacity > 0 && workers > capacity) {
            throw new AppException(ErrorCode.ERR_PRICE_WORKERS_EXCEED_CAPACITY, workers, capacity);
        }
    }

    /**
     * Tính lại dòng nhân công và dòng giờ thêm, giữ đơn giá cũ. Giờ thêm mỗi người = giờ thêm cũ + phần lố mới;
     * chưa có dòng giờ thêm thì tạo dòng mới ngay sau dòng nhân công, đơn giá theo bảng giá hiện tại.
     */
    private static void relabor(List<Line> lines, Basis basis, int workers, BigDecimal hours, BigDecimal extraHours,
                                QuoteChanges changes, PriceBook book) {
        ServicePrice labor = PriceBookLookup.systemService(book, SystemServiceCode.LABOR);
        ServicePrice overtime = PriceBookLookup.systemService(book, SystemServiceCode.LABOR_OVERTIME);
        int laborIndex = indexOfService(lines, labor.id());
        if (laborIndex < 0) {
            throw invalid("bản trước không có dòng nhân công");
        }
        int overtimeIndex = indexOfService(lines, overtime.id());

        BigDecimal previousPerPerson = BigDecimal.ZERO;
        if (overtimeIndex >= 0 && basis.workers() > 0) {
            previousPerPerson = lines.get(overtimeIndex).quantity()
                    .divide(BigDecimal.valueOf(basis.workers()), 2, RoundingMode.HALF_UP);
        }
        BigDecimal perPerson = previousPerPerson.add(extraHours).stripTrailingZeros();
        BigDecimal people = BigDecimal.valueOf(workers);

        Line laborLine = lines.get(laborIndex);
        lines.set(laborIndex, withQuantity(laborLine, people, laborLine.unitPrice(), laborLine.note()));

        if (perPerson.signum() <= 0) {
            return;
        }
        String note = workers + " người × " + NoteFormat.number(perPerson) + " giờ (" + hoursNote(hours, changes) + ")";
        if (overtimeIndex >= 0) {
            Line old = lines.get(overtimeIndex);
            lines.set(overtimeIndex, withQuantity(old, perPerson.multiply(people), old.unitPrice(), note));
            return;
        }
        if (!overtime.active()) {
            throw new AppException(ErrorCode.ERR_PRICE_SERVICE_INACTIVE, overtime.name());
        }
        lines.add(laborIndex + 1, withQuantity(Line.builder()
                .category(QuoteItemCategory.LABOR)
                .serviceId(overtime.id())
                .itemName(overtime.name())
                .unit(overtime.unit())
                .build(), perPerson.multiply(people), overtime.price(), note));
    }

    /** "tính 4,5h; hệ thống ghi 3,9h; quên bấm kết thúc". */
    private static String hoursNote(BigDecimal hours, QuoteChanges changes) {
        StringBuilder note = new StringBuilder("tính ").append(NoteFormat.number(hours)).append('h');
        if (changes.recordedHours() != null && changes.hours() != null
                && changes.hours().compareTo(changes.recordedHours()) != 0) {
            note.append("; hệ thống ghi ").append(NoteFormat.number(changes.recordedHours())).append('h');
        }
        if (changes.hoursReason() != null && !changes.hoursReason().isBlank()) {
            note.append("; ").append(changes.hoursReason().trim());
        }
        return note.toString();
    }

    private static int indexOfService(List<Line> lines, Integer serviceId) {
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (line != null && line.category() == QuoteItemCategory.LABOR && Objects.equals(line.serviceId(), serviceId)) {
                return i;
            }
        }
        return -1;
    }

    // ---------- Món thêm ----------

    /** Tính bằng engine theo bảng giá hiện tại, nên được kiểm như báo giá thường. */
    private static List<Line> additions(QuoteChanges changes, PriceBook book) {
        if (changes.materials().isEmpty() && changes.extras().isEmpty() && changes.offCatalog().isEmpty()) {
            return List.of();
        }
        return QuotePricingEngine.price(PricingInput.builder()
                .materials(changes.materials())
                .extras(changes.extras())
                .offCatalog(changes.offCatalog())
                .build(), book).lines();
    }

    // ---------- Tiện ích ----------

    /** Bản sao dòng với số lượng, đơn giá, ghi chú mới; thành tiền làm tròn theo đồng như engine. */
    private static Line withQuantity(Line line, BigDecimal quantity, BigDecimal unitPrice, String note) {
        return Line.builder()
                .category(line.category())
                .vehicleTypeId(line.vehicleTypeId())
                .serviceId(line.serviceId())
                .itemName(line.itemName())
                .unit(line.unit())
                .quantity(quantity)
                .unitPrice(unitPrice)
                .lineAmount(quantity.multiply(unitPrice).setScale(0, RoundingMode.HALF_UP))
                .isOffCatalog(line.isOffCatalog())
                .note(note)
                .build();
    }

    private static AppException invalid(String reason) {
        return new AppException(ErrorCode.ERR_PRICE_INVALID_INPUT, reason);
    }
}
