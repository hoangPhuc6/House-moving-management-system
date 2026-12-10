import { Ticket } from 'lucide-react';
import { KeyValue } from '@/components/ui';
import type { PricingResult } from '@/features/customer/services/types';
import { formatVND } from '@/services/format';

const qtyText = (q: number) => String(q).replace('.', ',');

/** Voucher khách đang áp lúc đặt đơn: số giảm tạm tính, chưa có trong PricingResult. */
export interface VoucherPreview {
  code: string;
  discount: number;
}

/** Bảng giá từng dòng (PricingResult của backend): dùng cho giá thuê xe lúc đặt và giá ở chi tiết đơn. */
export const PriceBreakdown = ({
  result,
  compact = false,
  voucher = null,
}: {
  result: PricingResult;
  compact?: boolean;
  voucher?: VoucherPreview | null;
}) => {
  // Giá ước tính chưa trừ voucher; backend trừ khi tạo đơn
  const preview = voucher && result.discountAmount === 0 ? voucher : null;
  const total = result.finalAmount - (preview?.discount ?? 0);
  return (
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
      {preview && (
        <KeyValue
          label={
            <span className="inline-flex items-center gap-1.5">
              <Ticket className="size-3.5" /> Voucher {preview.code}
            </span>
          }
          value={preview.discount > 0 ? `−${formatVND(preview.discount)}` : 'Chưa đạt điều kiện'}
          tone={preview.discount > 0 ? 'success' : undefined}
        />
      )}
      <div className="flex items-center justify-between gap-3 rounded-xl bg-orange-50 px-3 py-2.5">
        <span className="text-sm font-semibold text-slate-900">Tổng cộng</span>
        <span className="text-lg font-bold text-brand tabular-nums">{formatVND(total)}</span>
      </div>
      {preview && preview.discount > 0 ? (
        <p className="text-[11px] leading-relaxed text-slate-500">Tiền cọc tính trên tổng sau giảm, hiện trong báo giá gửi bạn.</p>
      ) : (
        <KeyValue label="Tiền cọc khi xác nhận" value={formatVND(result.depositRequired)} />
      )}
      <p className="text-[11px] leading-relaxed text-slate-500">
        Giá tính theo bảng giá hiện tại. Giá chốt nằm trong báo giá gửi bạn sau khi điều phối viên xác nhận còn xe & người.
      </p>
    </div>
  );
};
