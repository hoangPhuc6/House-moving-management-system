import { useEffect, useState } from 'react';
import { CheckCircle2, Loader2, Ticket, X, XCircle } from 'lucide-react';
import { Badge, Button, Input, cx } from '@/components/ui';
import { formatDateVN, formatVND } from '@/services/format';
import { FieldError, SectionCard } from './parts';
import type { BookingWizard, StepErrors } from './useBookingWizard';
import { VOUCHER_CODE_REGEX, discountText, normalizeVoucherCode, voucherConditions } from './voucher';

/** Ô nhập mã voucher lúc đặt đơn: kiểm mã qua API, giữ mã trong nháp và gửi kèm đơn. */
export const VoucherSection = ({ wizard, errors }: { wizard: BookingWizard; errors: StepErrors }) => {
  const { draft, update, voucher } = wizard;
  const truckOnly = draft.serviceMode === 'TRUCK_ONLY';
  const [input, setInput] = useState(draft.voucherCode);
  const [inputError, setInputError] = useState<string | null>(null);

  // Khôi phục nháp hoặc bỏ mã thì ô nhập theo mã đang áp
  useEffect(() => setInput(draft.voucherCode), [draft.voucherCode]);

  const apply = () => {
    const code = normalizeVoucherCode(input);
    if (!code) {
      setInputError('Nhập mã voucher');
      return;
    }
    if (!VOUCHER_CODE_REGEX.test(code)) {
      setInputError('Mã gồm 3–30 ký tự: chữ, số, "-" hoặc "_"');
      return;
    }
    setInputError(null);
    setInput(code);
    if (code === draft.voucherCode) wizard.reloadVoucher();
    else update('voucherCode', code);
  };

  const remove = () => {
    setInputError(null);
    update('voucherCode', '');
  };

  const applied = voucher.status !== 'none';

  return (
    <SectionCard
      id="voucher"
      icon={Ticket}
      title="Mã giảm giá"
      subtitle={truckOnly ? 'Không bắt buộc — trừ ngay vào giá thuê xe' : 'Không bắt buộc — số tiền giảm tính khi lập báo giá sau khảo sát'}
      action={<Badge tone="neutral">Tùy chọn</Badge>}
    >
      {/* Nằm trong form đặt đơn: không lồng form, Enter ở ô mã chỉ áp dụng mã thay vì sang bước sau */}
      <div className="flex gap-2">
        <div className="relative min-w-0 flex-1">
          <Ticket className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-slate-400" />
          <Input
            value={input}
            onChange={(e) => {
              setInput(e.target.value.toUpperCase());
              if (inputError) setInputError(null);
            }}
            invalid={Boolean(inputError)}
            placeholder="VD: CHAOHE2026"
            maxLength={30}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault();
                apply();
              }
            }}
            autoComplete="off"
            aria-label="Mã voucher"
            className="pl-10 font-mono text-base uppercase sm:text-sm"
          />
        </div>
        <Button type="button" variant="dark" onClick={apply} disabled={voucher.status === 'checking'}>
          Áp dụng
        </Button>
      </div>
      <FieldError message={inputError} />

      {applied && <VoucherResult wizard={wizard} onRemove={remove} />}
      {!inputError && <FieldError message={errors.voucher} />}
    </SectionCard>
  );
};

const VoucherResult = ({ wizard, onRemove }: { wizard: BookingWizard; onRemove: () => void }) => {
  const { voucher, draft } = wizard;
  const truckOnly = draft.serviceMode === 'TRUCK_ONLY';
  if (voucher.status === 'none') return null;

  const removeButton = (
    <button type="button" onClick={onRemove} className="grid size-7 shrink-0 place-items-center rounded-lg text-slate-500 hover:bg-white" aria-label="Bỏ mã voucher">
      <X className="size-4" />
    </button>
  );

  if (voucher.status === 'checking') {
    return (
      <p className="flex items-center gap-2 rounded-xl bg-slate-50 px-3 py-2.5 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang kiểm tra mã <b className="font-mono">{voucher.code}</b>…
      </p>
    );
  }

  if (voucher.status === 'error' || voucher.status === 'invalid') {
    const message = voucher.status === 'error' ? voucher.message : voucher.check.message;
    return (
      <div className="flex items-start gap-3 rounded-xl border border-rose-200 bg-rose-50/70 p-3">
        <XCircle className="mt-0.5 size-5 shrink-0 text-rose-500" />
        <div className="min-w-0 flex-1 text-sm">
          <p className="font-semibold text-rose-900">
            Mã <span className="font-mono">{voucher.code}</span> chưa dùng được
          </p>
          <p className="mt-0.5 text-rose-800/80">{message}</p>
          {voucher.status === 'error' && (
            <button type="button" onClick={wizard.reloadVoucher} className="mt-1 text-xs font-semibold text-rose-700 hover:underline">
              Thử kiểm tra lại
            </button>
          )}
        </div>
        {removeButton}
      </div>
    );
  }

  const { check, discount, belowMinOrder } = voucher;
  const conditions = voucherConditions(check);
  return (
    <div className={cx('flex items-start gap-3 rounded-xl border p-3', belowMinOrder ? 'border-amber-200 bg-amber-50/70' : 'border-emerald-200 bg-emerald-50/70')}>
      <CheckCircle2 className={cx('mt-0.5 size-5 shrink-0', belowMinOrder ? 'text-amber-500' : 'text-emerald-600')} />
      <div className="min-w-0 flex-1 text-sm">
        <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-900">
          <span className="font-mono">{check.code}</span>
          {check.name && <span className="font-medium text-slate-600">· {check.name}</span>}
        </p>
        <p className="mt-0.5 font-medium text-emerald-800">{discountText(check)}</p>
        {check.description && <p className="mt-0.5 text-xs text-slate-600">{check.description}</p>}
        <p className="mt-1 text-xs text-slate-500">
          {[...conditions, check.endsAt ? `HSD ${formatDateVN(check.endsAt.slice(0, 10))}` : null].filter(Boolean).join(' • ')}
        </p>
        {truckOnly && discount !== null && !belowMinOrder && discount > 0 && (
          <p className="mt-1.5 text-xs font-semibold text-emerald-700">Tạm giảm {formatVND(discount)} trên giá thuê hiện tại</p>
        )}
        {truckOnly && belowMinOrder && check.minOrderValue != null && (
          <p className="mt-1.5 text-xs font-semibold text-amber-800">Giá thuê hiện tại chưa đạt {formatVND(check.minOrderValue)} để dùng mã này</p>
        )}
        {!truckOnly && <p className="mt-1.5 text-xs text-slate-500">Mã được giữ cho đơn khi bạn gửi yêu cầu; số tiền giảm hiện trong báo giá.</p>}
      </div>
      {removeButton}
    </div>
  );
};
