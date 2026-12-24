import { useState } from 'react';
import { Banknote, Pencil } from 'lucide-react';
import { Alert, Badge, Button, Card } from '@/components/ui';
import { paymentApi } from '@/features/customer/services/paymentApi';
import type { CustomerPayment, RefundPayee } from '@/features/customer/services/types';
import { PayeeFields } from '@/features/payments/PayeeFields';
import { EMPTY_PAYEE, isPayeeValid, REFUND_STATUS_META, refundReasonLabel } from '@/features/payments/refund';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { formatDateTime } from './status';

const payeeOf = (p: CustomerPayment): RefundPayee | null =>
  p.payeeAccountNumber ? { bank: p.payeeBank ?? '', accountNumber: p.payeeAccountNumber, accountName: p.payeeAccountName ?? '' } : null;

/** others: các khoản khác của đơn cũng đang chờ và chưa có tài khoản, lưu một lần cho tất cả. */
const RefundItem = ({ refund, others, asks, onSaved }: { refund: CustomerPayment; others: CustomerPayment[]; asks: boolean; onSaved: () => void }) => {
  const { dispatch } = useApp();
  const saved = payeeOf(refund);
  const pending = refund.status === 'PENDING';
  const [editing, setEditing] = useState(false);
  const [draft, setDraft] = useState<RefundPayee | null>(null);
  const [tried, setTried] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const showForm = pending && (editing || (!saved && asks));
  // Đã từng nhận tiền ở đơn khác thì điền sẵn tài khoản đó.
  const last = useApiQuery((s) => paymentApi.lastPayee(s), [], showForm && !saved);
  const value = draft ?? saved ?? last.data ?? EMPTY_PAYEE;
  const meta = REFUND_STATUS_META[refund.status];

  const save = async () => {
    setTried(true);
    if (!isPayeeValid(value)) return;
    setSaving(true);
    setError(null);
    try {
      for (const r of saved ? [refund] : [refund, ...others]) await paymentApi.updatePayee(r.id, value);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã lưu tài khoản nhận tiền' });
      setEditing(false);
      setDraft(null);
      onSaved();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <li className="space-y-3 py-4 first:pt-0 last:pb-0">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <p className="text-sm font-semibold text-slate-900">{refundReasonLabel(refund.refundReason)}</p>
          <p className="text-xs text-slate-500">
            {refund.status === 'SUCCESS' && refund.confirmedAt ? `Chuyển lúc ${formatDateTime(refund.confirmedAt)}` : `Lập lúc ${formatDateTime(refund.createdAt)}`}
          </p>
        </div>
        <div className="flex items-center gap-3">
          <Badge tone={meta.tone}>{meta.label}</Badge>
          <span className="text-base font-bold tabular-nums">{formatVND(refund.amount)}</span>
        </div>
      </div>

      {saved && !showForm && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-700">
          <span>
            {saved.bank} · <b className="tabular-nums">{saved.accountNumber}</b> · {saved.accountName}
          </span>
          {pending && (
            <Button size="sm" variant="ghost" icon={Pencil} onClick={() => setEditing(true)}>
              Đổi
            </Button>
          )}
        </div>
      )}

      {showForm && (
        <div className="space-y-3">
          {!saved && <p className="text-sm text-slate-600">{others.length > 0 ? `Nhập tài khoản để MoveFlow chuyển cả ${others.length + 1} khoản đang chờ cho bạn.` : 'Nhập tài khoản để MoveFlow chuyển khoản này cho bạn.'}</p>}
          <PayeeFields value={value} onChange={setDraft} showErrors={tried} />
          {error && <Alert tone="danger" title={error} />}
          <div className="flex justify-end gap-2">
            {editing && (
              <Button size="sm" variant="secondary" onClick={() => { setEditing(false); setDraft(null); }}>
                Thôi
              </Button>
            )}
            <Button size="sm" disabled={saving} onClick={() => void save()}>
              {saving ? 'Đang lưu…' : 'Lưu tài khoản'}
            </Button>
          </div>
        </div>
      )}
    </li>
  );
};

/** Tiền MoveFlow trả lại cho đơn: hoàn cọc, bồi thường, tiền thừa. Không có khoản nào thì không hiện. */
export const RefundPanel = ({ payments, onChanged }: { payments: CustomerPayment[]; onChanged: () => void }) => {
  const refunds = payments.filter((p) => p.paymentType === 'REFUND' && (p.status === 'PENDING' || p.status === 'SUCCESS'));
  if (refunds.length === 0) return null;
  const missing = refunds.filter((p) => p.status === 'PENDING' && !p.payeeAccountNumber);
  return (
    <Card>
      <p className="mb-4 flex items-center gap-2 text-base font-semibold text-slate-900">
        <Banknote className="size-5 text-brand" /> Tiền MoveFlow trả bạn
      </p>
      <ul className="divide-y divide-slate-100">
        {refunds.map((r) => (
          <RefundItem key={r.id} refund={r} asks={r.id === missing[0]?.id} others={missing.filter((m) => m.id !== r.id)} onSaved={onChanged} />
        ))}
      </ul>
    </Card>
  );
};
