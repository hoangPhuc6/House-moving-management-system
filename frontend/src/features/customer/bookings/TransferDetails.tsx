import type { ReactNode } from 'react';
import { Copy } from 'lucide-react';
import { Alert } from '@/components/ui';
import { formatVND } from '@/services/format';
import { useApp } from '@/services/store/AppStore';

export const CopyText = ({ value, label }: { value: string; label: string }) => {
  const { dispatch } = useApp();
  const copy = () =>
    void navigator.clipboard
      ?.writeText(value)
      .then(() => dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã chép ${label}` }))
      .catch(() => undefined);
  return (
    <button type="button" onClick={copy} className="inline-flex items-center gap-1.5 rounded-lg px-1.5 py-0.5 font-bold tabular-nums text-slate-900 hover:bg-slate-100" title={`Chép ${label}`}>
      {value} <Copy className="size-3.5 text-slate-400" />
    </button>
  );
};

/** QR chuyển khoản kèm số tiền, nội dung bắt buộc và tài khoản nhận (dùng cho cọc và thanh toán cuối). */
export const TransferDetails = ({
  amount,
  amountLabel,
  amountHint,
  paymentCode,
  bankCode,
  accountNumber,
  accountName,
  qrUrl,
  extra,
}: {
  amount: number;
  amountLabel: string;
  amountHint?: ReactNode;
  paymentCode: string;
  bankCode: string | null;
  accountNumber: string | null;
  accountName: string | null;
  qrUrl: string | null;
  extra?: ReactNode;
}) => (
  <div className="space-y-3">
    <div className="grid gap-4 sm:grid-cols-[200px_1fr] sm:items-start">
      {qrUrl ? (
        <img src={qrUrl} alt={`QR chuyển khoản ${formatVND(amount)}`} className="mx-auto size-[200px] rounded-xl border border-slate-200 bg-white object-contain p-2" />
      ) : (
        <div className="grid h-[200px] place-items-center rounded-xl border border-dashed border-slate-300 bg-white px-4 text-center text-xs text-slate-500">
          Chưa có mã QR vì hệ thống chưa cấu hình tài khoản nhận. Vui lòng liên hệ MoveFlow để nhận số tài khoản.
        </div>
      )}
      <div className="space-y-2 text-sm">
        <div>
          <p className="text-xs text-slate-500">{amountLabel}</p>
          <p className="text-2xl font-bold tracking-tight text-brand tabular-nums">{formatVND(amount)}</p>
          {amountHint && <p className="text-xs text-slate-500">{amountHint}</p>}
        </div>
        <div>
          <p className="text-xs text-slate-500">Nội dung chuyển khoản (bắt buộc ghi đúng)</p>
          <CopyText value={paymentCode} label="nội dung chuyển khoản" />
        </div>
        {accountNumber && (
          <div>
            <p className="text-xs text-slate-500">Tài khoản nhận</p>
            <p className="font-semibold text-slate-900">
              {bankCode} • <CopyText value={accountNumber} label="số tài khoản" />
            </p>
            {accountName && <p className="text-xs text-slate-600">{accountName}</p>}
          </div>
        )}
        {extra}
      </div>
    </div>
    <Alert tone="warning" title="Vui lòng không sửa số tiền và nội dung chuyển khoản">
      Sai nội dung thì hệ thống không nhận ra đơn của bạn và không tự xác nhận được.
    </Alert>
  </div>
);
