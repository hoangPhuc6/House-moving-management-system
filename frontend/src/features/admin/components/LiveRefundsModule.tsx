import { useState } from 'react';
import { Banknote, CheckCircle2, Loader2, Pencil, Plus, Receipt, RefreshCw, ShieldCheck, Wallet, XCircle } from 'lucide-react';
import { Alert, Badge, Button, Card, EmptyState, Field, Input, Modal, PageHeader, Stat, Tabs } from '@/components/ui';
import { CreateRefundModal } from '@/features/admin/components/CreateRefundModal';
import { AdminPeriodPicker } from '@/features/admin/components/PeriodPicker';
import { useAdminPeriod, useAdminQuery } from '@/features/admin/hooks';
import { dashboardApi } from '@/features/admin/services/dashboardApi';
import { managementPaymentApi, type ManagedPayment } from '@/features/coordinator/services/coordinatorApi';
import type { RefundPayee } from '@/features/customer/services/types';
import { PayeeFields } from '@/features/payments/PayeeFields';
import { EMPTY_PAYEE, isPayeeValid, REFUND_STATUS_META, refundReasonLabel } from '@/features/payments/refund';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatTime, formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';

const ts = (iso: string | null | undefined) => (iso ? new Date(iso).getTime() : 0);
const sum = (xs: ManagedPayment[]) => xs.reduce((s, p) => s + Number(p.amount), 0);

type Dialog = { kind: 'pay' | 'payee' | 'reject'; refund: ManagedPayment };

/** Tiền phải trả lại khách: hoàn cọc, bồi thường, tiền thừa, tiền chuyển nhầm. Admin chuyển khoản rồi xác nhận ở đây. */
export const LiveRefundsModule = () => {
  const { dispatch, reload } = useApp();
  const query = useAdminQuery();
  const { inPeriodTs, range } = useAdminPeriod();
  const [tab, setTab] = useState<'PENDING' | 'DONE'>('PENDING');
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [creating, setCreating] = useState(false);
  const list = useApiQuery((s) => managementPaymentApi.search({ paymentType: 'REFUND', size: 500 }, s), []);
  const totals = useApiQuery((s) => dashboardApi.get({ from: range.start, to: range.end }, s), [range.start, range.end]);
  const revenue = totals.data?.revenue;

  const refresh = () => {
    list.reload();
    totals.reload();
    void reload?.();
  };
  const all = list.data?.items ?? [];
  const pending = all.filter((p) => p.status === 'PENDING').sort((a, b) => ts(a.createdAt) - ts(b.createdAt));
  const done = all.filter((p) => p.status !== 'PENDING' && inPeriodTs(ts(p.confirmedAt ?? p.createdAt)));
  const k = query.trim().toLowerCase();
  const rows = (tab === 'PENDING' ? pending : done).filter(
    (p) => !k || [p.bookingCode, p.contactName, p.contactPhone].some((x) => x?.toLowerCase().includes(k)),
  );
  const close = (message?: string) => {
    setDialog(null);
    setCreating(false);
    if (message) {
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
      refresh();
    }
  };

  return (
    <>
      <PageHeader
        eyebrow="Tài chính"
        title="Hoàn tiền"
        subtitle="Các khoản phải trả lại khách. Chuyển khoản xong thì bấm xác nhận để đóng phiếu."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Button variant="secondary" size="sm" icon={RefreshCw} onClick={refresh} disabled={list.loading}>
              Tải lại
            </Button>
            <Button size="sm" icon={Plus} onClick={() => setCreating(true)}>
              Lập phiếu hoàn
            </Button>
            <AdminPeriodPicker />
          </div>
        }
      />
      <div className="mb-4 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Stat label="Chờ chuyển" value={formatVND(sum(pending))} icon={Receipt} tone="warning" hint={`${pending.length} phiếu, mọi kỳ`} />
        <Stat label="Đã hoàn trong kỳ" value={formatVND(revenue?.refunded ?? 0)} icon={Banknote} tone="info" hint="Không gồm bồi thường" />
        <Stat label="Đã bồi thường trong kỳ" value={formatVND(revenue?.compensated ?? 0)} icon={ShieldCheck} tone="danger" />
        <Stat label="Thực thu trong kỳ" value={formatVND(revenue?.net ?? 0)} icon={Wallet} tone="success" hint={`Đã thu ${formatVND(revenue?.collected ?? 0)} trừ hoàn và bồi thường`} />
      </div>
      <Tabs
        className="mb-4"
        value={tab}
        onChange={setTab}
        tabs={[
          { id: 'PENDING', label: `Chờ chuyển (${pending.length})`, icon: Receipt },
          { id: 'DONE', label: 'Đã xử lý trong kỳ', icon: CheckCircle2 },
        ]}
      />
      {Boolean(list.error) && (
        <Alert tone="danger" title="Không tải được phiếu hoàn" className="mb-4">
          {errorMessage(list.error)}
        </Alert>
      )}
      <Card padded={false}>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[920px] text-sm">
            <thead>
              <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                <th className="px-6 py-3">Đơn / khách</th>
                <th className="px-3 py-3">Lý do trả</th>
                <th className="px-3 py-3 text-right">Số tiền</th>
                <th className="px-3 py-3">Tài khoản nhận</th>
                <th className="px-6 py-3 text-right">{tab === 'PENDING' ? 'Xử lý' : 'Trạng thái'}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {list.loading && !list.data && (
                <tr>
                  <td colSpan={5} className="p-6">
                    <Loader2 className="mx-auto size-5 animate-spin text-slate-400" />
                  </td>
                </tr>
              )}
              {list.data && rows.length === 0 && (
                <tr>
                  <td colSpan={5} className="p-6">
                    <EmptyState icon={CheckCircle2} title={tab === 'PENDING' ? 'Không có khoản nào chờ chuyển' : 'Chưa xử lý phiếu nào trong kỳ'} />
                  </td>
                </tr>
              )}
              {rows.map((p) => (
                <tr key={p.id} className="align-top">
                  <td className="px-6 py-4">
                    <p className="font-semibold tabular-nums">#{p.bookingCode}</p>
                    <p className="text-xs text-slate-500">{[p.contactName, p.contactPhone].filter(Boolean).join(' · ')}</p>
                  </td>
                  <td className="max-w-xs px-3 py-4">
                    <p className="font-medium text-slate-900">{refundReasonLabel(p.refundReason)}</p>
                    {p.note && <p className="text-xs text-slate-500">{p.note}</p>}
                    <p className="text-xs text-slate-400 tabular-nums">Lập {formatTime(ts(p.createdAt))}</p>
                  </td>
                  <td className="px-3 py-4 text-right font-semibold whitespace-nowrap tabular-nums">{formatVND(Number(p.amount))}</td>
                  <td className="px-3 py-4">
                    {p.payeeAccountNumber ? (
                      <>
                        <p className="font-medium text-slate-900">
                          {p.payeeBank} · <span className="tabular-nums">{p.payeeAccountNumber}</span>
                        </p>
                        <p className="text-xs text-slate-500">{p.payeeAccountName}</p>
                      </>
                    ) : (
                      <span className="text-xs text-amber-700">{p.status === 'PENDING' ? 'Khách chưa nhập' : 'Không có'}</span>
                    )}
                    {p.status === 'PENDING' && (
                      <button type="button" onClick={() => setDialog({ kind: 'payee', refund: p })} className="mt-1 inline-flex items-center gap-1 text-xs font-semibold text-brand hover:underline">
                        <Pencil className="size-3" /> {p.payeeAccountNumber ? 'Sửa' : 'Nhập giúp khách'}
                      </button>
                    )}
                  </td>
                  <td className="px-6 py-4">
                    {p.status === 'PENDING' ? (
                      <div className="flex justify-end gap-1.5">
                        <Button size="sm" variant="ghost" icon={XCircle} className="text-rose-600 hover:bg-rose-50" onClick={() => setDialog({ kind: 'reject', refund: p })}>
                          Không trả
                        </Button>
                        <Button size="sm" variant="success" icon={CheckCircle2} onClick={() => setDialog({ kind: 'pay', refund: p })}>
                          Đã chuyển
                        </Button>
                      </div>
                    ) : (
                      <div className="text-right">
                        <Badge tone={REFUND_STATUS_META[p.status].tone}>{REFUND_STATUS_META[p.status].label}</Badge>
                        {p.confirmedAt && <p className="mt-1 text-xs text-slate-500 tabular-nums">{formatTime(ts(p.confirmedAt))}</p>}
                        {p.transactionCode && <p className="font-mono text-xs text-slate-500">{p.transactionCode}</p>}
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
      {creating && <CreateRefundModal pending={pending} onClose={close} />}
      {dialog && <RefundDialog key={`${dialog.kind}-${dialog.refund.id}`} {...dialog} onClose={close} />}
    </>
  );
};

const RefundDialog = ({ kind, refund, onClose }: Dialog & { onClose: (message?: string) => void }) => {
  const [text, setText] = useState('');
  const [payee, setPayee] = useState<RefundPayee>(
    refund.payeeAccountNumber
      ? { bank: refund.payeeBank ?? '', accountNumber: refund.payeeAccountNumber, accountName: refund.payeeAccountName ?? '' }
      : EMPTY_PAYEE,
  );
  const [tried, setTried] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const amount = formatVND(Number(refund.amount));

  const submit = async () => {
    setTried(true);
    if (kind === 'payee' && !isPayeeValid(payee)) return;
    if (kind === 'reject' && !text.trim()) return;
    setSaving(true);
    setError(null);
    try {
      if (kind === 'payee') {
        await managementPaymentApi.updatePayee(refund.id, payee);
        onClose('Đã lưu tài khoản nhận tiền');
      } else if (kind === 'pay') {
        await managementPaymentApi.confirm(refund.id, undefined, text);
        onClose(`Đã ghi nhận chuyển ${amount} cho đơn #${refund.bookingCode}`);
      } else {
        await managementPaymentApi.reject(refund.id, text);
        onClose(`Đã đóng phiếu ${amount} của đơn #${refund.bookingCode}, không trả`);
      }
    } catch (e) {
      setError(errorMessage(e));
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      tone={kind === 'reject' ? 'danger' : undefined}
      onClose={() => onClose()}
      title={{ pay: 'Xác nhận đã chuyển tiền', payee: 'Tài khoản nhận tiền của khách', reject: 'Không trả khoản này?' }[kind]}
      footer={
        <>
          <Button variant="secondary" disabled={saving} onClick={() => onClose()}>
            Quay lại
          </Button>
          <Button variant={kind === 'reject' ? 'danger' : kind === 'pay' ? 'success' : 'primary'} disabled={saving} onClick={() => void submit()}>
            {saving ? 'Đang lưu…' : { pay: 'Đã chuyển', payee: 'Lưu', reject: 'Không trả' }[kind]}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        {kind !== 'payee' && (
          <p>
            <b className="text-slate-900 tabular-nums">{amount}</b> · {refundReasonLabel(refund.refundReason)} · đơn #{refund.bookingCode}
          </p>
        )}
        {kind === 'pay' &&
          (refund.payeeAccountNumber ? (
            <div className="rounded-xl bg-slate-50 px-3 py-2 text-slate-800">
              {refund.payeeBank} · <b className="tabular-nums">{refund.payeeAccountNumber}</b> · {refund.payeeAccountName}
            </div>
          ) : (
            <Alert tone="warning" title="Khách chưa nhập tài khoản nhận">Chỉ xác nhận khi bạn đã trả tiền cho khách bằng cách khác.</Alert>
          ))}
        {kind === 'pay' && (
          <Field label="Mã giao dịch ngân hàng (không bắt buộc)">
            <Input value={text} maxLength={255} onChange={(e) => setText(e.target.value)} />
          </Field>
        )}
        {kind === 'payee' && <PayeeFields value={payee} onChange={setPayee} showErrors={tried} />}
        {kind === 'reject' && (
          <>
            <p>Phiếu đóng lại và không mở lại được. Khách sẽ không nhận khoản này.</p>
            <Field label="Lý do" error={tried && !text.trim() ? 'Nhập lý do không trả' : null}>
              <Input value={text} maxLength={500} onChange={(e) => setText(e.target.value)} placeholder="VD: Đã trả tiền mặt lúc bàn giao" />
            </Field>
          </>
        )}
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};
