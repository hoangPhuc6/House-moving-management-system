import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Banknote, CheckCircle2, CircleDollarSign, Clock, Loader2, QrCode, RefreshCw, Wallet, XCircle } from 'lucide-react';
import { Alert, Badge, Button, Card, CardHeader, EmptyState, Field, Input, Modal, PageHeader, Select, Stat } from '@/components/ui';
import { PAYMENT_STATUS_META } from '@/features/admin/constants';
import { AdminPeriodPicker } from '@/features/admin/components/PeriodPicker';
import { useAdminPeriod } from '@/features/admin/hooks';
import { managementPaymentApi, type ManagedPayment } from '@/features/coordinator/services/coordinatorApi';
import type { PaymentMethod } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { formatTime, formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { orderRefs } from '@/services/store/apiBridge';

const TYPE_LABEL: Record<ManagedPayment['paymentType'], string> = { DEPOSIT: 'Đặt cọc', FINAL: 'Thanh toán cuối', REFUND: 'Hoàn tiền' };
const METHOD_TEXT: Record<PaymentMethod, string> = { BANK_TRANSFER: 'Chuyển khoản', CASH: 'Tiền mặt' };

const ts = (iso: string | null | undefined) => (iso ? new Date(iso).getTime() : 0);
const matches = (q: string, ...xs: (string | null | undefined)[]) => {
  const k = q.trim().toLowerCase();
  return !k || xs.some((x) => x?.toLowerCase().includes(k));
};

/** Phiếu cần ghi nhận: cọc của đơn chờ cọc, hoặc thanh toán cuối của đơn đã bàn giao. */
interface RecordTarget {
  bookingId: number;
  bookingCode: string;
  customerName: string;
  type: 'DEPOSIT' | 'FINAL';
  amount: number;
}

/** Thanh toán & công nợ trên dữ liệu thật: ghi nhận cọc / thanh toán cuối, xác nhận hoặc từ chối phiếu chờ. */
export const LivePaymentsModule = ({ query }: { query: string }) => {
  const { state, dispatch, reload } = useApp();
  const { inPeriodTs } = useAdminPeriod();
  const ledgerQ = useApiQuery((s) => managementPaymentApi.search({ size: 200 }, s), []);
  const debtQ = useApiQuery((s) => managementPaymentApi.receivables({ size: 100 }, s), []);

  const [target, setTarget] = useState<RecordTarget | null>(null);
  const [rejecting, setRejecting] = useState<ManagedPayment | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);

  const refreshAll = () => {
    ledgerQ.reload();
    debtQ.reload();
    void reload?.();
  };
  const toast = (tone: 'success' | 'danger', message: string) => dispatch({ type: 'PUSH_TOAST', tone, message });

  const nameOf = useMemo(() => new Map(state.orders.map((o) => [o.id, o.customerName])), [state.orders]);

  // Đơn đang chờ khách cọc (đã gửi báo giá).
  const awaitingDeposit = state.orders
    .map((o) => ({ o, ref: orderRefs.get(o.id) }))
    .filter(({ o, ref }) => ref?.apiStatus === 'SURVEYED_PENDING_CONFIRM' && matches(query, o.id, o.customerName, o.phone));

  const ledgerAll = (ledgerQ.data?.items ?? []).map((p) => ({ ...p, amount: Number(p.amount) }));
  const ledger = ledgerAll.filter((p) => inPeriodTs(ts(p.createdAt)) && matches(query, p.bookingCode, nameOf.get(p.bookingCode)));
  // Đơn chờ cọc mà khách mới chuyển một phần: hệ thống tự cộng dồn, Admin không phải làm gì
  const awaitingCodes = new Set(awaitingDeposit.map(({ o }) => o.id));
  const isPartialDeposit = (p: (typeof ledgerAll)[number]) =>
    p.status === 'PENDING' && p.paymentType === 'DEPOSIT' && !!p.transactionCode?.startsWith('SEPAY-') && awaitingCodes.has(p.bookingCode);
  const received = new Map<string, number>();
  for (const p of ledgerAll.filter(isPartialDeposit)) received.set(p.bookingCode, (received.get(p.bookingCode) ?? 0) + p.amount);
  const pendingAll = ledgerAll.filter((p) => p.status === 'PENDING' && !isPartialDeposit(p) && matches(query, p.bookingCode));
  const collected = ledger.filter((p) => p.status === 'SUCCESS' && p.paymentType !== 'REFUND').reduce((s, p) => s + p.amount, 0);

  const debtors = (debtQ.data?.items ?? [])
    .map((r) => ({ ...r, remaining: Number(r.remaining), amountDue: Number(r.amountDue), depositPaid: Number(r.depositPaid), finalPaid: Number(r.finalPaid) }))
    .filter((r) => matches(query, r.bookingCode, r.contactName, r.contactPhone));
  const receivable = debtors.reduce((s, r) => s + r.remaining, 0);

  const approve = async (p: ManagedPayment) => {
    setBusyId(p.id);
    try {
      await managementPaymentApi.confirm(p.id);
      toast('success', `Đã xác nhận ${formatVND(p.amount)} cho đơn #${p.bookingCode}`);
      refreshAll();
    } catch (e) {
      toast('danger', errorMessage(e));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <>
      <PageHeader
        eyebrow="Tài chính"
        title="Thanh toán & công nợ"
        actions={
          <div className="flex items-center gap-2">
            <Button variant="secondary" size="sm" icon={RefreshCw} onClick={refreshAll} disabled={ledgerQ.loading || debtQ.loading}>
              Tải lại
            </Button>
            <AdminPeriodPicker />
          </div>
        }
      />
      <div className="mb-4 grid gap-4 sm:grid-cols-3">
        <Stat label="Đã thu thành công" value={formatVND(collected)} icon={Wallet} tone="success" hint="Cọc + thanh toán cuối trong kỳ" />
        <Stat label="Còn phải thu" value={formatVND(receivable)} icon={CircleDollarSign} tone="warning" hint={`${debtors.length} đơn còn nợ`} />
        <Stat label="Chờ xử lý" value={awaitingDeposit.length + pendingAll.length} icon={Clock} tone="brand" hint={`${awaitingDeposit.length} đơn chưa cọc · ${pendingAll.length} phiếu chờ xác nhận`} />
      </div>

      <div className="space-y-4">
        {/* Đơn đã gửi báo giá mà chưa nhận cọc: SePay báo tiền về thì tự rời danh sách, Admin chỉ ghi tay khi cần */}
        <Card padded={false}>
          <div className="p-6 pb-4">
            <CardHeader title="Đơn đã báo giá, khách chưa cọc" icon={QrCode} subtitle="Danh sách để theo dõi, chưa có tiền vào. Khách chuyển đủ cọc thì SePay tự xác nhận và đơn rời khỏi đây; chuyển thiếu thì chờ khách chuyển nốt. Chỉ ghi nhận bằng tay khi thu tiền mặt hoặc SePay không báo về." />
          </div>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[720px] text-sm">
              <thead>
                <tr className="border-y border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <th className="px-6 py-3">Đơn</th>
                  <th className="px-3 py-3 text-right">Tổng báo giá</th>
                  <th className="px-3 py-3 text-right">Tiền cọc</th>
                  <th className="px-3 py-3">Hạn cọc</th>
                  <th className="px-3 py-3">Tiền cọc về</th>
                  <th className="px-6 py-3 text-right">Xử lý</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {awaitingDeposit.length === 0 && (
                  <tr><td colSpan={6} className="p-6"><EmptyState icon={CheckCircle2} title="Không có đơn nào chưa cọc" /></td></tr>
                )}
                {awaitingDeposit.map(({ o, ref }) => {
                  const q = ref!.quotation;
                  const got = received.get(o.id) ?? 0;
                  const expired = q?.validUntil ? ts(q.validUntil) <= Date.now() : false;
                  return (
                    <tr key={o.id}>
                      <td className="px-6 py-3.5">
                        <p className="font-semibold tabular-nums">#{o.id}</p>
                        <p className="text-xs text-slate-500">{o.customerName} · {o.phone}</p>
                      </td>
                      <td className="px-3 py-3.5 text-right tabular-nums">{q ? formatVND(Number(q.finalAmount)) : '—'}</td>
                      <td className="px-3 py-3.5 text-right font-semibold tabular-nums">{formatVND(o.depositRequired)}</td>
                      <td className="px-3 py-3.5">
                        {q?.validUntil ? (
                          <Badge tone={expired ? 'danger' : 'warning'} dot>{expired ? 'Đã hết hạn' : formatTime(ts(q.validUntil))}</Badge>
                        ) : '—'}
                      </td>
                      <td className="px-3 py-3.5">
                        {got > 0 ? <Badge tone="warning" dot>Đã nhận {formatVND(got)}, chờ chuyển nốt</Badge> : <Badge tone="neutral" dot>Chưa có</Badge>}
                      </td>
                      <td className="px-6 py-3.5 text-right">
                        <Button
                          size="sm"
                          variant="secondary"
                          icon={Wallet}
                          disabled={expired || o.depositRequired - got <= 0}
                          onClick={() => setTarget({ bookingId: ref!.bookingId, bookingCode: o.id, customerName: o.customerName, type: 'DEPOSIT', amount: o.depositRequired - got })}
                        >
                          Ghi nhận bằng tay
                        </Button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </Card>

        {/* Sổ giao dịch thật */}
        <Card padded={false}>
          <div className="p-6 pb-4"><CardHeader title="Giao dịch trong kỳ" icon={Banknote} subtitle="Phiếu do SePay báo về hoặc nhân viên ghi nhận" /></div>
          {ledgerQ.error ? (
            <div className="px-6 pb-6"><Alert tone="danger" title="Không tải được giao dịch">{errorMessage(ledgerQ.error)}</Alert></div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[880px] text-sm">
                <thead>
                  <tr className="border-y border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                    <th className="px-6 py-3">Đơn</th><th className="px-3 py-3">Loại</th><th className="px-3 py-3">Phương thức / mã GD</th>
                    <th className="px-3 py-3 text-right">Số tiền</th><th className="px-3 py-3">Trạng thái</th><th className="px-6 py-3 text-right">Xử lý</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {ledgerQ.loading && !ledgerQ.data && (
                    <tr><td colSpan={6} className="p-6 text-center text-slate-500"><Loader2 className="mx-auto size-5 animate-spin" /></td></tr>
                  )}
                  {ledgerQ.data && ledger.length === 0 && (
                    <tr><td colSpan={6} className="p-6"><EmptyState icon={Banknote} title="Chưa có giao dịch trong kỳ" /></td></tr>
                  )}
                  {ledger.map((p) => (
                    <tr key={p.id}>
                      <td className="px-6 py-3.5">
                        <p className="font-semibold tabular-nums">#{p.bookingCode}</p>
                        <p className="text-xs text-slate-500">{formatTime(ts(p.createdAt))}{nameOf.get(p.bookingCode) ? ` · ${nameOf.get(p.bookingCode)}` : ''}</p>
                      </td>
                      <td className="px-3 py-3.5">{TYPE_LABEL[p.paymentType]}</td>
                      <td className="px-3 py-3.5">
                        <p>{METHOD_TEXT[p.paymentMethod]}</p>
                        {p.transactionCode && <p className="font-mono text-xs text-slate-500">{p.transactionCode}</p>}
                        {p.status === 'PENDING' && <PaymentNote id={p.id} />}
                      </td>
                      <td className="px-3 py-3.5 text-right font-semibold tabular-nums">{formatVND(p.amount)}</td>
                      <td className="px-3 py-3.5"><Badge tone={PAYMENT_STATUS_META[p.status].tone} dot>{PAYMENT_STATUS_META[p.status].label}</Badge></td>
                      <td className="px-6 py-3.5">
                        {p.status === 'PENDING' && p.paymentType === 'REFUND' && (
                          <Link to={ROUTES.admin.finance} className="block text-right text-sm font-semibold text-brand hover:underline">Xử lý ở Hoàn tiền</Link>
                        )}
                        {p.status === 'PENDING' && p.paymentType !== 'REFUND' && (
                          <div className="flex justify-end gap-1.5">
                            <Button size="sm" variant="ghost" icon={XCircle} className="text-rose-600 hover:bg-rose-50" disabled={busyId === p.id} onClick={() => setRejecting(p)}>
                              Từ chối
                            </Button>
                            <Button size="sm" variant="success" icon={CheckCircle2} disabled={busyId === p.id} onClick={() => void approve(p)}>
                              Xác nhận đã nhận
                            </Button>
                          </div>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>

        {/* Công nợ: đơn đã bàn giao còn phải thu */}
        <Card padded={false}>
          <div className="p-6 pb-4"><CardHeader title="Công nợ theo đơn" icon={CircleDollarSign} subtitle="Giá chốt + phí chờ − cọc − thanh toán cuối đã thu. Khách chuyển khoản thì SePay tự xác nhận; chỉ ghi nhận bằng tay khi thu tiền mặt hoặc SePay không báo về." /></div>
          {debtQ.error ? (
            <div className="px-6 pb-6"><Alert tone="danger" title="Không tải được công nợ">{errorMessage(debtQ.error)}</Alert></div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[720px] text-sm">
                <thead>
                  <tr className="border-y border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                    <th className="px-6 py-3">Đơn</th><th className="px-3 py-3 text-right">Phải trả</th><th className="px-3 py-3 text-right">Đã thu</th>
                    <th className="px-3 py-3 text-right">Còn nợ</th><th className="px-6 py-3 text-right">Xử lý</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {debtQ.data && debtors.length === 0 && (
                    <tr><td colSpan={5} className="p-6"><EmptyState icon={CheckCircle2} title="Không có công nợ" /></td></tr>
                  )}
                  {debtors.map((r) => (
                    <tr key={r.bookingId}>
                      <td className="px-6 py-3.5">
                        <p className="font-semibold tabular-nums">#{r.bookingCode}</p>
                        <p className="text-xs text-slate-500">{r.contactName}{r.handoverConfirmed ? '' : ' · khách chưa xác nhận quyết toán'}</p>
                      </td>
                      <td className="px-3 py-3.5 text-right tabular-nums">{formatVND(r.amountDue + r.depositPaid)}</td>
                      <td className="px-3 py-3.5 text-right tabular-nums text-emerald-600">{formatVND(r.depositPaid + r.finalPaid)}</td>
                      <td className="px-3 py-3.5 text-right font-semibold tabular-nums text-rose-600">{formatVND(r.remaining)}</td>
                      <td className="px-6 py-3.5 text-right">
                        <Button
                          size="sm"
                          variant="secondary"
                          icon={Wallet}
                          disabled={!r.handoverConfirmed}
                          title={r.handoverConfirmed ? undefined : 'Chờ khách xác nhận quyết toán'}
                          onClick={() => setTarget({ bookingId: r.bookingId, bookingCode: r.bookingCode, customerName: r.contactName, type: 'FINAL', amount: r.remaining })}
                        >
                          Ghi nhận đã thu
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>
      </div>

      <RecordModal
        target={target}
        onClose={() => setTarget(null)}
        onDone={(msg) => {
          toast('success', msg);
          setTarget(null);
          refreshAll();
        }}
      />
      <RejectModal
        payment={rejecting}
        onClose={() => setRejecting(null)}
        onDone={(msg) => {
          toast('success', msg);
          setRejecting(null);
          refreshAll();
        }}
      />
    </>
  );
};

/** Ghi chú SePay của phiếu chờ (ngân hàng, mã tham chiếu, nội dung chuyển khoản). */
const PaymentNote = ({ id }: { id: number }) => {
  const q = useApiQuery((s) => managementPaymentApi.detail(id, s), [id]);
  if (!q.data?.note) return null;
  return <p className="mt-0.5 max-w-xs text-xs text-amber-700">{q.data.note}</p>;
};

const RecordModal = ({ target, onClose, onDone }: { target: RecordTarget | null; onClose: () => void; onDone: (msg: string) => void }) => {
  const [amount, setAmount] = useState(0);
  const [method, setMethod] = useState<PaymentMethod>('BANK_TRANSFER');
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [openFor, setOpenFor] = useState<RecordTarget | null>(null);

  // Mở cho đơn mới thì điền sẵn số tiền.
  if (target !== openFor) {
    setOpenFor(target);
    if (target) {
      setAmount(target.amount);
      setMethod('BANK_TRANSFER');
      setNote('');
      setError(null);
    }
  }
  if (!target) return null;

  const deposit = target.type === 'DEPOSIT';
  const short = deposit && amount < target.amount;

  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      await managementPaymentApi.recordManual({ bookingId: target.bookingId, paymentMethod: method, paymentType: target.type, amount, note });
      onDone(deposit ? `Đã xác nhận cọc đơn #${target.bookingCode} — đơn chuyển sang chờ xếp xe` : `Đã ghi nhận ${formatVND(amount)} cho đơn #${target.bookingCode}`);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      onClose={onClose}
      title={deposit ? `Ghi nhận cọc bằng tay · #${target.bookingCode}` : `Ghi nhận thanh toán cuối · #${target.bookingCode}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>Hủy</Button>
          <Button variant="success" icon={saving ? Loader2 : CheckCircle2} disabled={saving || amount < 1000 || short} onClick={() => void submit()}>
            Xác nhận
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <p className="text-sm text-slate-600">
          Khách hàng <b>{target.customerName}</b>.{' '}
          {deposit
            ? 'Xác nhận nghĩa là khách đồng ý báo giá: báo giá được chốt và đơn chuyển sang chờ xếp xe.'
            : 'Thu đủ công nợ thì đơn được xét hoàn tất.'}
        </p>
        <Field label="Số tiền đã nhận" hint={formatVND(amount)} error={short ? `Tối thiểu ${formatVND(target.amount)} (số còn thiếu để đủ cọc).` : null}>
          <Input type="number" min={0} step={50_000} value={amount} onChange={(e) => setAmount(Math.max(0, Number(e.target.value)))} />
        </Field>
        <Field label="Hình thức">
          <Select value={method} onChange={(e) => setMethod(e.target.value as PaymentMethod)}>
            <option value="BANK_TRANSFER">Chuyển khoản</option>
            <option value="CASH">Tiền mặt</option>
          </Select>
        </Field>
        <Field label="Ghi chú (không bắt buộc)">
          <Input value={note} maxLength={500} onChange={(e) => setNote(e.target.value)} placeholder="VD: MB Bank, mã GD FT2612…" />
        </Field>
        {error && <Alert tone="danger">{error}</Alert>}
      </div>
    </Modal>
  );
};

const RejectModal = ({ payment, onClose, onDone }: { payment: ManagedPayment | null; onClose: () => void; onDone: (msg: string) => void }) => {
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  if (!payment) return null;

  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      await managementPaymentApi.reject(payment.id, reason);
      setReason('');
      onDone(`Đã từ chối phiếu ${formatVND(Number(payment.amount))} của đơn #${payment.bookingCode}`);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      tone="danger"
      onClose={onClose}
      title={`Từ chối phiếu · #${payment.bookingCode}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>Hủy</Button>
          <Button variant="danger" icon={XCircle} disabled={saving} onClick={() => void submit()}>Từ chối</Button>
        </>
      }
    >
      <div className="space-y-4">
        <p className="text-sm text-slate-600">{payment.transactionCode?.startsWith('SEPAY-')
            ? 'SePay đã báo tiền vào tài khoản, nên hệ thống tự lập phiếu trả lại khách ở trang Hoàn tiền.'
            : 'Phiếu chuyển sang thất bại, không tính vào tiền đã thu.'}</p>
        <Field label="Lý do">
          <Input value={reason} onChange={(e) => setReason(e.target.value)} placeholder="VD: Không thấy tiền về, sai nội dung" />
        </Field>
        {error && <Alert tone="danger">{error}</Alert>}
      </div>
    </Modal>
  );
};
