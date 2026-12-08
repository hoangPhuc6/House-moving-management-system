import { KeyValue } from '@/components/ui';
import type { PricingResult } from '@/features/customer/services/types';
import { formatVND } from '@/services/format';

const qtyText = (q: number) => String(q).replace('.', ',');

/** Bảng giá từng dòng (PricingResult của backend): dùng cho giá thuê xe lúc đặt và giá ở chi tiết đơn. */
export const PriceBreakdown = ({ result, compact = false }: { result: PricingResult; compact?: boolean }) => (
  <div className="space-y-2">
    {!compact && (
      <ul className="divide-y divide-slate-100 text-sm">
        {result.lines.map((l, i) => (
          <li key={`${l.itemName}-${i}`} className="flex items-start justify-between gap-3 py-2">
            <div className="min-w-0">
              <p className="font-medium text-slate-800">{l.itemName}</p>
              <p className="text-xs text-slate-500 tabular-nums">
                {qtyText(l.quantity)} {l.unit} × {formatVND(l.unitPrice)}
                {l.note && <> • {l.note}</>}
              </p>
            </div>
            <span className="shrink-0 font-semibold tabular-nums text-slate-900">{formatVND(l.lineAmount)}</span>
          </li>
        ))}
      </ul>
    )}
    {result.discountAmount > 0 && <KeyValue label="Giảm giá" value={`−${formatVND(result.discountAmount)}`} tone="success" />}
    <div className="flex items-center justify-between gap-3 rounded-xl bg-orange-50 px-3 py-2.5">
      <span className="text-sm font-semibold text-slate-900">Tổng cộng</span>
      <span className="text-lg font-bold text-brand tabular-nums">{formatVND(result.finalAmount)}</span>
    </div>
    <KeyValue label="Tiền cọc khi xác nhận" value={formatVND(result.depositRequired)} />
    <p className="text-[11px] leading-relaxed text-slate-500">
      Giá tính theo bảng giá hiện tại. Giá chốt nằm trong báo giá gửi bạn sau khi điều phối viên xác nhận còn xe & người.
    </p>
  </div>
);
