import { Logo } from '@/components/Logo';
import { cx } from '@/components/ui';
import type { CustomerPayment, Quotation } from '@/features/customer/services/types';
import { refundReasonLabel } from '@/features/payments/refund';
import { formatVND } from '@/services/format';

export interface ReceiptData {
  bookingCode: string;
  status: 'COMPLETED' | 'CANCELLED' | 'OPEN';
  customerName: string;
  phone: string;
  fromAddress: string;
  toAddress: string;
  /** "20/12/2026 · 08:00" */
  movedAt: string;
  /** Bản giá đang áp dụng; null khi đơn đã hủy hoặc chưa có giá. */
  quotation: Quotation | null;
  waitFee: number;
  payments: CustomerPayment[];
}

const METHOD = { BANK_TRANSFER: 'Chuyển khoản', CASH: 'Tiền mặt' } as const;
const dateTime = (iso?: string) => (iso ? new Date(iso).toLocaleString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' }) : '');
const qty = (n: number) => Number(n).toLocaleString('vi-VN');

const paymentName = (p: CustomerPayment) =>
  p.paymentType === 'REFUND'
    ? refundReasonLabel(p.refundReason)
    : p.transactionCode?.startsWith('CREDIT-')
      ? 'Đặt cọc bằng cọc bảo lưu'
      : p.paymentType === 'DEPOSIT'
        ? 'Đặt cọc'
        : 'Thanh toán cuối';

/** Mã bút toán khách tra được ở ngân hàng; mã nội bộ của hệ thống thì không in. */
const bankCode = (p: CustomerPayment) => (p.transactionCode && !/^(CREDIT|DEP|PAY)-/.test(p.transactionCode) ? p.transactionCode.replace(/^SEPAY-/, '') : '');

const Row = ({ label, value, strong }: { label: string; value: string; strong?: boolean }) => (
  <div className={cx('flex justify-between gap-6 py-1', strong && 'border-t border-slate-300 pt-2 text-base font-bold text-slate-900')}>
    <span>{label}</span>
    <span className="tabular-nums">{value}</span>
  </div>
);

/** Tờ biên nhận khổ A4: các khoản của đơn, những lần khách trả và công ty trả lại. */
export const ReceiptSheet = ({ data }: { data: ReceiptData }) => {
  const paid = data.payments.filter((p) => p.status === 'SUCCESS').sort((a, b) => (a.confirmedAt ?? a.createdAt).localeCompare(b.confirmedAt ?? b.createdAt));
  const totalOf = (f: (p: CustomerPayment) => boolean) => paid.filter(f).reduce((s, p) => s + Number(p.amount), 0);
  const received = totalOf((p) => p.paymentType !== 'REFUND');
  const compensated = totalOf((p) => p.refundReason === 'CLAIM');
  const refunded = totalOf((p) => p.paymentType === 'REFUND') - compensated;
  const owed = data.payments.filter((p) => p.paymentType === 'REFUND' && p.status === 'PENDING').reduce((s, p) => s + Number(p.amount), 0);
  const q = data.quotation;
  const total = q ? Number(q.finalAmount) + data.waitFee : 0;
  const left = Math.max(0, total - received);

  return (
    <article className="mx-auto w-full max-w-[794px] bg-white p-6 text-sm text-slate-700 shadow-sm ring-1 ring-slate-200 sm:p-10 print:max-w-none print:p-0 print:shadow-none print:ring-0">
      <header className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-300 pb-5">
        <div>
          <Logo />
          <p className="mt-1 text-xs text-slate-500">Dịch vụ chuyển nhà · Hotline 1900 6868</p>
        </div>
        <div className="sm:text-right">
          <h1 className="text-xl font-bold text-slate-900">{data.status === 'COMPLETED' ? 'Biên nhận thanh toán' : 'Bảng kê thanh toán'}</h1>
          <p className="mt-1 tabular-nums">Đơn {data.bookingCode}</p>
          <p className="text-xs text-slate-500 tabular-nums">In lúc {dateTime(new Date().toISOString())}</p>
        </div>
      </header>

      <dl className="grid gap-x-8 gap-y-1.5 border-b border-slate-200 py-5 sm:grid-cols-[110px_1fr]">
        {[
          ['Khách hàng', [data.customerName, data.phone].filter(Boolean).join(' · ')],
          ['Điểm đi', data.fromAddress],
          ['Điểm đến', data.toAddress],
          ['Lịch chuyển', data.movedAt],
        ].map(([k, v]) => (
          <div key={k} className="contents">
            <dt className="text-slate-500">{k}</dt>
            <dd className="font-medium text-slate-900">{v}</dd>
          </div>
        ))}
      </dl>

      {data.status === 'CANCELLED' && <p className="border-b border-slate-200 py-4 font-medium text-slate-900">Đơn đã hủy. Dưới đây là các khoản đã thu và đã trả lại.</p>}
      {data.status === 'OPEN' && <p className="border-b border-slate-200 py-4 font-medium text-slate-900">Đơn chưa hoàn tất, số tiền có thể còn thay đổi.</p>}

      {q && (
        <section className="py-5">
          <h2 className="mb-2 font-semibold text-slate-900">Các khoản của đơn</h2>
          <table className="w-full">
            <thead>
              <tr className="border-b border-slate-300 text-left text-xs text-slate-500">
                <th className="py-2 pr-3 font-medium">Hạng mục</th>
                <th className="hidden px-3 py-2 text-right font-medium sm:table-cell print:table-cell">Số lượng</th>
                <th className="hidden px-3 py-2 text-right font-medium sm:table-cell print:table-cell">Đơn giá</th>
                <th className="py-2 pl-3 text-right font-medium">Thành tiền</th>
              </tr>
            </thead>
            <tbody>
              {q.items.map((i) => (
                <tr key={i.id} className="break-inside-avoid border-b border-slate-100 align-top">
                  <td className="py-2 pr-3 text-slate-900">
                    {i.itemName}
                    <span className="block text-xs text-slate-500 tabular-nums sm:hidden print:hidden">
                      {qty(i.quantity)} {i.unit} × {formatVND(i.unitPrice)}
                    </span>
                  </td>
                  <td className="hidden px-3 py-2 text-right whitespace-nowrap tabular-nums sm:table-cell print:table-cell">
                    {qty(i.quantity)} {i.unit}
                  </td>
                  <td className="hidden px-3 py-2 text-right whitespace-nowrap tabular-nums sm:table-cell print:table-cell">{formatVND(i.unitPrice)}</td>
                  <td className="py-2 pl-3 text-right font-medium whitespace-nowrap text-slate-900 tabular-nums">{formatVND(i.lineAmount)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="mt-3 ml-auto max-w-xs break-inside-avoid">
            {q.discountAmount > 0 && <Row label="Giảm giá" value={`−${formatVND(q.discountAmount)}`} />}
            {data.waitFee > 0 && <Row label="Phí chờ" value={formatVND(data.waitFee)} />}
            <Row label="Tổng cộng" value={formatVND(total)} strong />
          </div>
        </section>
      )}

      <section className="border-t border-slate-200 py-5">
        <h2 className="mb-2 font-semibold text-slate-900">Các lần thanh toán</h2>
        {paid.length === 0 ? (
          <p className="text-slate-500">Chưa có khoản nào được xác nhận.</p>
        ) : (
          <ul className="divide-y divide-slate-100">
            {paid.map((p) => (
              <li key={p.id} className="flex break-inside-avoid justify-between gap-4 py-2">
                <div>
                  <p className="text-slate-900">{paymentName(p)}</p>
                  <p className="text-xs text-slate-500 tabular-nums">
                    {[dateTime(p.confirmedAt ?? p.createdAt), METHOD[p.paymentMethod], bankCode(p) && `mã ${bankCode(p)}`].filter(Boolean).join(' · ')}
                  </p>
                </div>
                <span className="font-medium whitespace-nowrap text-slate-900 tabular-nums">
                  {p.paymentType === 'REFUND' ? '−' : ''}
                  {formatVND(p.amount)}
                </span>
              </li>
            ))}
          </ul>
        )}
        <div className="mt-3 ml-auto max-w-xs break-inside-avoid">
          <Row label="Khách đã trả" value={formatVND(received)} />
          {refunded > 0 && <Row label="Công ty đã hoàn" value={`−${formatVND(refunded)}`} />}
          {compensated > 0 && <Row label="Công ty đã bồi thường" value={`−${formatVND(compensated)}`} />}
          {q && left > 0 && data.status !== 'CANCELLED' ? (
            <Row label="Còn phải trả" value={formatVND(left)} strong />
          ) : (
            <Row label="Khách chi trả thực tế" value={formatVND(received - refunded - compensated)} strong />
          )}
          {owed > 0 && <Row label="Công ty còn trả khách" value={formatVND(owed)} />}
        </div>
      </section>

      <footer className="border-t border-slate-200 pt-4 text-xs text-slate-500">Biên nhận nội bộ của MoveFlow, không thay thế hóa đơn giá trị gia tăng.</footer>
    </article>
  );
};
