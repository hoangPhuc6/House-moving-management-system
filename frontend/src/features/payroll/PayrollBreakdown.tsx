import type { ReactNode } from 'react';
import { Pencil, Trash2 } from 'lucide-react';
import { Badge, Button, cx, type Tone } from '@/components/ui';
import { formatVND } from '@/services/format';
import type { AdjustmentType, PayrollAdjustment, PayrollDetail, PayrollStatus, PayrollTrip } from './payrollApi';

export const PAYROLL_STATUS: Record<PayrollStatus, { label: string; tone: Tone }> = {
  DRAFT: { label: 'Nháp', tone: 'neutral' },
  APPROVED: { label: 'Đã duyệt', tone: 'info' },
  PAID: { label: 'Đã trả', tone: 'success' },
};

export const ADJUSTMENT_LABEL: Record<AdjustmentType, string> = {
  BONUS: 'Thưởng',
  ADVANCE: 'Tạm ứng',
  DAMAGE: 'Bồi thường tài sản',
  INSURANCE: 'Bảo hiểm',
  TAX: 'Thuế TNCN',
};

/** "2026-12" → "12/2026". */
export const monthLabel = (month: string) => month.split('-').reverse().join('/');

const numberText = (n: number) => n.toLocaleString('vi-VN');

const Row = ({ label, hint, amount, minus, strong }: { label: string; hint?: ReactNode; amount: number; minus?: boolean; strong?: boolean }) => (
  <div className={cx('flex items-start justify-between gap-4 py-2', strong && 'border-t border-slate-200 pt-3')}>
    <div className="min-w-0">
      <p className={cx('text-sm', strong ? 'font-semibold text-slate-900' : 'text-slate-700')}>{label}</p>
      {hint && <p className="text-xs text-slate-500">{hint}</p>}
    </div>
    <p className={cx('shrink-0 tabular-nums', strong ? 'text-lg font-bold text-slate-900' : 'text-sm font-medium text-slate-900')}>
      {minus && amount > 0 ? '−' : ''}
      {formatVND(amount)}
    </p>
  </div>
);

const Section = ({ title, children }: { title: string; children: ReactNode }) => (
  <section className="mt-6">
    <h4 className="mb-2 text-[13px] font-semibold text-slate-900">{title}</h4>
    {children}
  </section>
);

/** Diễn giải bảng lương, dùng chung cho Admin và phiếu lương nhân viên. Truyền onEditTrip / onRemove thì hiện nút sửa. */
export const PayrollBreakdown = ({
  detail,
  busy,
  onEditTrip,
  onRemove,
  estimate,
}: {
  detail: PayrollDetail;
  /** Bản tạm tính tháng đang chạy: chưa có thưởng, khấu trừ. */
  estimate?: boolean;
  busy?: boolean;
  onEditTrip?: (trip: PayrollTrip) => void;
  onRemove?: (adjustment: PayrollAdjustment) => void;
}) => {
  const s = detail.summary;
  // Điều phối hưởng lương tháng, không có công theo chuyến. Người vừa đổi vai trò giữa tháng vẫn còn chuyến thì vẫn hiện.
  const byTrips = s.role === 'STAFF' || detail.trips.length > 0;
  const payableDays = Math.max(0, s.standardDays - s.preHireDays - s.unpaidDays);
  return (
    <>
      <div className="divide-y divide-slate-100">
        <Row label="Lương cơ bản" hint={`${formatVND(s.baseSalary)} × ${numberText(payableDays)}/${s.standardDays} ngày công`} amount={s.basePay} />
        {byTrips && (
          <>
            <Row
              label="Công cộng thêm"
              hint={`${numberText(s.totalHours)} giờ × ${formatVND(s.hourlyRate)} = ${formatVND(s.tripPayTotal)}, lương cơ bản đã gồm ${formatVND(s.includedPay)}`}
              amount={s.tripExtraPay}
            />
            <Row label="Phụ cấp lái xe" amount={s.driverPay} />
          </>
        )}
        {!estimate && (
          <>
            <Row label="Thưởng" amount={s.bonusTotal} />
            <Row label="Khấu trừ" amount={s.deductionTotal} minus />
          </>
        )}
        <Row label={estimate ? 'Tạm tính' : 'Thực nhận'} amount={s.netPay} strong />
      </div>

      {byTrips && (
        <Section title="Các chuyến trong tháng">
          {detail.trips.length === 0 ? (
            <p className="text-sm text-slate-500">Không có chuyến nào bàn giao trong tháng.</p>
          ) : (
            <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
              {detail.trips.map((t) => (
                <li key={t.id ?? t.bookingCode} className={cx('flex items-start justify-between gap-3 px-4 py-3', t.needsReview && 'bg-amber-50/70')}>
                  <div className="min-w-0 text-sm">
                    <p className="font-mono font-semibold text-slate-900">{t.bookingCode}</p>
                    <p className="text-xs text-slate-500">
                      {t.handedOverAt.slice(0, 10).split('-').reverse().join('/')} • {t.role === 'DRIVER' ? 'Tài xế' : 'Bốc xếp'}
                      {t.hours != null && ` • ${numberText(t.hours)} giờ`}
                    </p>
                    {t.needsReview && <p className="mt-1 text-xs font-medium text-amber-700">{estimate ? 'Chờ Quản trị viên nhập giờ công' : t.replacedMidTrip ? 'Bị thay giữa chuyến, cần nhập giờ' : 'Chưa có giờ làm, cần nhập giờ'}</p>}
                    {t.note && <p className="mt-1 text-xs text-slate-600">Đã sửa: {t.note}</p>}
                  </div>
                  <div className="flex shrink-0 items-start gap-2">
                    <div className="text-right text-sm tabular-nums">
                      <p className="font-medium text-slate-900">{formatVND(t.tripPay)}</p>
                      {t.driverAllowance > 0 && <p className="text-xs text-slate-500">+ {formatVND(t.driverAllowance)} lái xe</p>}
                    </div>
                    {onEditTrip && (
                      <Button size="sm" variant="ghost" icon={Pencil} disabled={busy} aria-label={`Sửa giờ công chuyến ${t.bookingCode}`} onClick={() => onEditTrip(t)} />
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Section>
      )}

      {!estimate && (
        <Section title="Thưởng và khấu trừ">
          {detail.adjustments.length === 0 ? (
            <p className="text-sm text-slate-500">Chưa có khoản nào.</p>
          ) : (
            <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
              {detail.adjustments.map((a) => (
                <li key={a.id} className="flex items-start justify-between gap-3 px-4 py-3">
                  <div className="min-w-0">
                    <Badge tone={a.type === 'BONUS' ? 'success' : 'warning'}>{ADJUSTMENT_LABEL[a.type]}</Badge>
                    <p className="mt-1 text-sm break-words text-slate-600">{a.reason}</p>
                  </div>
                  <div className="flex shrink-0 items-start gap-2">
                    <p className="text-sm font-medium tabular-nums text-slate-900">
                      {a.type === 'BONUS' ? '+' : '−'}
                      {formatVND(a.amount)}
                    </p>
                    {onRemove && (
                      <Button size="sm" variant="ghost" icon={Trash2} disabled={busy} aria-label={`Xóa khoản ${ADJUSTMENT_LABEL[a.type]}`} onClick={() => onRemove(a)} />
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Section>
      )}
    </>
  );
};
