import { useEffect, useRef, useState } from 'react';
import { CheckCircle2, ChevronDown, Clock, FileText, Hourglass, Loader2, QrCode, RefreshCw, XCircle } from 'lucide-react';
import { Alert, Badge, Button, Card, Divider, Field, KeyValue, Modal, type Tone, cx } from '@/components/ui';
import { ApiError, errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';
import { useApiQuery } from '@/hooks/useApiQuery';
import { useApp, useNow } from '@/services/store/AppStore';
import type { BookingStatus, Quotation, QuotationStatus, QuoteItemCategory } from '@/features/customer/services/types';
import { quotationApi } from '@/features/customer/services/quotationApi';
import { paymentApi } from '@/features/customer/services/paymentApi';
import { formatDate, formatDateTime } from './status';
import { TransferDetails } from './TransferDetails';

export const QUOTE_STATUS: Record<QuotationStatus, { label: string; tone: Tone }> = {
  SENT: { label: 'Chờ bạn phản hồi', tone: 'brand' },
  ACCEPTED: { label: 'Đang áp dụng', tone: 'success' },
  REJECTED: { label: 'Đã từ chối', tone: 'danger' },
  SUPERSEDED: { label: 'Đã thay bằng bản mới', tone: 'neutral' },
  EXPIRED: { label: 'Hết hạn', tone: 'neutral' },
};

const GROUPS: { label: string; categories: QuoteItemCategory[] }[] = [
  { label: 'Vận chuyển', categories: ['VEHICLE', 'OUT_OF_AREA'] },
  { label: 'Nhân công', categories: ['LABOR'] },
  { label: 'Vật tư', categories: ['MATERIAL'] },
  { label: 'Dịch vụ thêm', categories: ['SERVICE'] },
  { label: 'Phụ phí', categories: ['SURCHARGE'] },
];

/** Đơn đã cọc, chưa bàn giao: bản phát sinh (không hạn) chấp nhận / từ chối ngay tại đây. */
const REVISION_STATUSES: BookingStatus[] = ['QUOTED_PENDING_SCHEDULE', 'ASSIGNED', 'IN_TRANSIT'];

const qty = (n: number) => String(n).replace('.', ',');

/** "2026-12-10T07:00:00" (giờ VN, không múi giờ) → epoch theo giờ máy. */
const toEpoch = (iso: string) => new Date(iso).getTime();

const leftText = (ms: number) => {
  const h = Math.floor(ms / 3_600_000);
  const m = Math.floor((ms % 3_600_000) / 60_000);
  return h >= 24 ? `${Math.floor(h / 24)} ngày ${h % 24} giờ` : h > 0 ? `${h} giờ ${m} phút` : `${Math.max(m, 1)} phút`;
};

const Deadline = ({ validUntil }: { validUntil: string }) => {
  const now = useNow(30_000);
  const left = toEpoch(validUntil) - now;
  if (left <= 0) return <Badge tone="danger" icon={Hourglass}>Đã quá hạn {formatDateTime(validUntil)}</Badge>;
  return (
    <Badge tone={left < 6 * 3_600_000 ? 'danger' : 'warning'} icon={Clock}>
      Hạn cọc {formatDateTime(validUntil)} • còn {leftText(left)}
    </Badge>
  );
};

/** Các dòng báo giá theo nhóm, kèm tạm tính / giảm giá / tổng / cọc. */
export const QuoteBody = ({ q }: { q: Quotation }) => {
  const groups = GROUPS.map((g) => ({ ...g, items: q.items.filter((i) => g.categories.includes(i.category)) })).filter((g) => g.items.length > 0);
  return (
    <div className="space-y-3">
      <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200 text-sm">
        {groups.map((g) => (
          <li key={g.label} className="px-3 py-2.5">
            <p className="mb-1 text-[11px] font-semibold uppercase tracking-wider text-slate-400">{g.label}</p>
            <ul className="space-y-1.5">
              {g.items.map((i) => (
                <li key={i.id} className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <p className="font-medium text-slate-800">{i.itemName}</p>
                    <p className="text-xs text-slate-500 tabular-nums">
                      {qty(i.quantity)} {i.unit} × {formatVND(i.unitPrice)}
                      {i.note && <> • {i.note}</>}
                    </p>
                  </div>
                  <p className="shrink-0 font-semibold tabular-nums text-slate-900">{formatVND(i.lineAmount)}</p>
                </li>
              ))}
            </ul>
          </li>
        ))}
        {groups.length === 0 && <li className="px-3 py-4 text-center text-slate-400">Báo giá chưa có hạng mục.</li>}
      </ul>
      <div className="space-y-1">
        <KeyValue label="Tạm tính" value={formatVND(q.amount)} />
        {q.discountAmount > 0 && <KeyValue label="Giảm giá (voucher)" value={`−${formatVND(q.discountAmount)}`} tone="success" />}
        <KeyValue label="Tổng thanh toán" value={formatVND(q.finalAmount)} strong />
        {q.validUntil && q.depositRequired > 0 && <KeyValue label="Tiền cọc" value={formatVND(q.depositRequired)} tone="brand" />}
      </div>
      {q.note && <p className="whitespace-pre-line rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-600">Ghi chú: {q.note}</p>}
    </div>
  );
};

export const QuoteMeta = ({ q }: { q: Quotation }) => (
  <p className="text-xs text-slate-500">
    Phiên bản {q.version} • lập {formatDateTime(q.createdAt)}
    {q.createdByName ? <> bởi {q.createdByName}</> : q.createdById == null && <> bởi hệ thống</>}
    {q.acceptedAt && <> • chấp nhận {formatDateTime(q.acceptedAt)}</>}
  </p>
);

/** Chu kỳ tự hỏi lại xem SePay đã báo tiền về chưa, trong lúc khách đang mở khung QR. */
const DEPOSIT_POLL_MS = 4_000;
/** Cứ ngần này lần hỏi thì kiểm lại khung giờ: khách khác cọc trước thì phải ẩn QR ngay. */
const SLOT_POLL_EVERY = 4;
const SLOT_FULL_CODE = 4011;

/** Khung chuyển cọc qua QR cho bản lập trước khi cọc: chuyển cọc = chấp nhận báo giá. */
export const DepositBox = ({ bookingId, onRefresh }: { bookingId: number; onRefresh: () => void }) => {
  const info = useApiQuery((s) => paymentApi.depositInfo(bookingId, s), [bookingId]);
  const payments = useApiQuery((s) => paymentApi.listByBooking(bookingId, s), [bookingId]);
  const credits = useApiQuery((s) => paymentApi.depositCredits(s), [bookingId]);
  const [creditBusy, setCreditBusy] = useState(false);
  const [creditError, setCreditError] = useState<string | null>(null);
  const { dispatch } = useApp();
  const pendingDeposits = payments.data?.filter((p) => p.paymentType === 'DEPOSIT' && p.status === 'PENDING') ?? [];

  const [checking, setChecking] = useState(false);
  const [checkResult, setCheckResult] = useState<{ tone: 'warning' | 'danger'; text: string } | null>(null);
  const confirmed = useRef(false);
  /** Số tiền cọc đã nhận; có thì thay khung QR bằng màn hình thành công để khách không chuyển thêm. */
  const [paidAmount, setPaidAmount] = useState<number | null>(null);

  /** Hỏi backend đã có phiếu cọc chưa. manual = khách bấm nút: luôn trả lời, kể cả khi chưa thấy tiền. */
  const check = async (manual: boolean) => {
    if (confirmed.current) return;
    if (manual) {
      setChecking(true);
      setCheckResult(null);
    }
    try {
      const deposits = (await paymentApi.listByBooking(bookingId)).filter((p) => p.paymentType === 'DEPOSIT');
      // Khách có thể chuyển làm nhiều lần: đủ cọc thì mọi phiếu cùng thành SUCCESS
      const paid = deposits.filter((p) => p.status === 'SUCCESS').reduce((sum, p) => sum + p.amount, 0);
      const waiting = deposits.filter((p) => p.status === 'PENDING').length;
      if (confirmed.current) return;
      if (paid > 0) {
        confirmed.current = true;
        setPaidAmount(paid);
        dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã nhận cọc ${formatVND(paid)}, đơn chuyển sang chờ xếp xe.` });
        onRefresh();
      } else if (waiting !== pendingDeposits.length) {
        // Vừa nhận thêm một lần chuyển chưa đủ: đổi QR sang số còn thiếu
        setCheckResult(null);
        payments.reload();
        info.reload();
      } else if (manual) {
        setCheckResult({ tone: 'warning', text: 'Tiền thường về sau vài giây đến vài phút, trang này tự cập nhật khi nhận được. Nếu đã bị trừ tiền mà chờ lâu, hãy kiểm tra lại số tiền và nội dung chuyển khoản.' });
      }
    } catch (e) {
      if (manual) setCheckResult({ tone: 'danger', text: errorMessage(e) });
    } finally {
      if (manual) setChecking(false);
    }
  };
  const reloadInfo = info.reload;
  const checkRef = useRef(check);
  checkRef.current = check;
  useEffect(() => {
    let ticks = 0;
    const t = window.setInterval(() => {
      if (document.hidden) return;
      ticks += 1;
      const recheckSlot = ticks % SLOT_POLL_EVERY === 0;
      void checkRef.current(false).then(() => {
        if (recheckSlot && !confirmed.current) reloadInfo();
      });
    }, DEPOSIT_POLL_MS);
    return () => window.clearInterval(t);
  }, [bookingId, reloadInfo]);

  const toggleCredit = async (on: boolean) => {
    setCreditBusy(true);
    setCreditError(null);
    try {
      if (on) {
        const r = await paymentApi.applyCredit(bookingId);
        dispatch({
          type: 'PUSH_TOAST',
          tone: 'success',
          message: r.confirmed ? `Đã dùng ${formatVND(r.creditApplied)} cọc bảo lưu, đơn đã được chốt.` : `Đã trừ ${formatVND(r.creditApplied)} cọc bảo lưu, bạn chuyển thêm ${formatVND(r.remaining)}.`,
        });
        if (r.confirmed) {
          confirmed.current = true;
          setPaidAmount(r.creditApplied);
          onRefresh();
          return;
        }
      } else {
        await paymentApi.releaseCredit(bookingId);
      }
      info.reload();
      credits.reload();
    } catch (e) {
      setCreditError(errorMessage(e));
    } finally {
      setCreditBusy(false);
    }
  };

  /** Tiền đã chuyển trước đủ cọc của báo giá mới: khách bấm là đồng ý báo giá. */
  const confirmReceived = async () => {
    setCreditBusy(true);
    setCreditError(null);
    try {
      await paymentApi.confirmReceived(bookingId);
      await check(false);
    } catch (e) {
      setCreditError(errorMessage(e));
    } finally {
      setCreditBusy(false);
    }
  };

  if (paidAmount !== null) {
    return (
      <div role="status" className="flex flex-col items-center gap-2 rounded-2xl border border-emerald-200 bg-emerald-50 px-4 py-8 text-center">
        <CheckCircle2 className="size-14 text-emerald-600" />
        <p className="text-lg font-bold text-slate-900">Đặt cọc thành công</p>
        <p className="text-2xl font-bold tracking-tight text-emerald-700 tabular-nums">{formatVND(paidAmount)}</p>
        <p className="max-w-sm text-sm text-slate-600">
          Báo giá{info.data ? ` của đơn ${info.data.bookingCode}` : ''} đã được chốt. MoveFlow sẽ xếp xe và đội cho bạn, bạn không cần chuyển thêm.
        </p>
      </div>
    );
  }
  if (info.error instanceof ApiError && info.error.code === SLOT_FULL_CODE) {
    return (
      <Alert tone="danger" title="Khung giờ này vừa hết xe, bạn khoan chuyển cọc">
        Có khách khác đặt cọc trước cho đúng giờ của bạn. Đóng cửa sổ này, bấm <b>Xin dời lịch</b> để chọn giờ khác, điều phối duyệt xong thì mở lại để đặt cọc. Báo giá giữ nguyên. Nếu đã lỡ chuyển tiền, MoveFlow sẽ gọi bạn để chốt giờ khác.
      </Alert>
    );
  }
  if (info.error) {
    return (
      <Alert tone="danger" title="Chưa tải được thông tin cọc" action={<Button size="sm" variant="secondary" icon={RefreshCw} onClick={info.reload}>Thử lại</Button>}>
        {errorMessage(info.error)}
      </Alert>
    );
  }
  if (!info.data) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải thông tin cọc…
      </p>
    );
  }
  const d = info.data;
  const usable = credits.data ?? [];
  const usableTotal = usable.reduce((sum, c) => sum + c.amount, 0);
  return (
    <div className="space-y-3 rounded-2xl border border-brand/30 bg-brand/5 p-4">
      <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
        <QrCode className="size-4 text-brand" /> Chuyển cọc để chốt báo giá
      </p>
      {usable.length > 0 && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-white p-3 text-sm">
          <div className="min-w-0">
            <p className="font-semibold text-slate-900">
              {d.creditApplied > 0 ? `Đã trừ ${formatVND(d.creditApplied)} cọc bảo lưu` : `Bạn có ${formatVND(usableTotal)} cọc bảo lưu`}
            </p>
            <p className="text-xs text-slate-500">
              {d.creditApplied > 0 ? 'Số tiền bên dưới là phần còn phải chuyển.' : `Từ đơn ${usable.map((c) => c.sourceBookingCode).join(', ')}, dùng trước ${formatDate(usable[0]!.expiresAt)}.`}
            </p>
          </div>
          <Button size="sm" variant={d.creditApplied > 0 ? 'secondary' : 'primary'} disabled={creditBusy} onClick={() => void toggleCredit(d.creditApplied === 0)}>
            {creditBusy ? 'Đang xử lý…' : d.creditApplied > 0 ? 'Bỏ dùng' : 'Dùng cọc bảo lưu'}
          </Button>
        </div>
      )}
      {creditError && <Alert tone="danger" title={creditError} />}
      {d.receivedAmount > 0 && d.depositAmount > 0 && (
        <Alert tone="info" title={`Đã nhận ${formatVND(d.receivedAmount)}, còn thiếu ${formatVND(d.depositAmount)}`}>
          Mã QR bên dưới đã đổi sang đúng số còn thiếu, chuyển nốt là đơn tự chốt. Quá hạn mà chưa đủ thì MoveFlow hoàn lại số đã nhận.
        </Alert>
      )}
      {d.receivedAmount > 0 && d.depositAmount <= 0 ? (
        <Alert
          tone="success"
          title={`Số tiền ${formatVND(d.receivedAmount)} bạn đã chuyển đủ cọc cho báo giá này`}
          action={
            <Button size="sm" disabled={creditBusy} onClick={() => void confirmReceived()}>
              {creditBusy ? 'Đang xử lý…' : 'Đồng ý báo giá'}
            </Button>
          }
        >
          Bạn không cần chuyển thêm, bấm đồng ý để chốt đơn.
        </Alert>
      ) : (
        <TransferDetails
          amount={d.depositAmount}
          amountLabel={d.receivedAmount > 0 ? 'Số tiền còn thiếu' : 'Số tiền cọc'}
          amountHint={<>trên tổng {formatVND(d.finalAmount)}</>}
          paymentCode={d.paymentCode}
          bankCode={d.bankCode}
          accountNumber={d.accountNumber}
          accountName={d.accountName}
          qrUrl={d.qrUrl}
          extra={d.validUntil && <Deadline validUntil={d.validUntil} />}
        />
      )}
      <ul className="list-disc space-y-1 pl-5 text-xs text-slate-600">
        <li>Quét QR bằng ứng dụng ngân hàng; số tiền và nội dung đã điền sẵn.</li>
        <li>Chuyển cọc là đồng ý báo giá này, không cần bấm chấp nhận. MoveFlow xác nhận xong, đơn chuyển sang chờ xếp xe.</li>
        <li>Chuyển thiếu thì mã QR đổi sang số còn thiếu để bạn chuyển nốt; chuyển dư thì phần dư trừ vào tiền trả sau.</li>
        <li>Quá hạn mà chưa đủ cọc thì đơn tự hết hạn.</li>
      </ul>
      {checkResult && (
        <Alert tone={checkResult.tone} title={checkResult.tone === 'warning' ? 'Chưa thấy tiền cọc về' : 'Chưa kiểm tra được'}>
          {checkResult.text}
        </Alert>
      )}
      <Button variant="secondary" size="sm" icon={RefreshCw} onClick={() => void check(true)} disabled={checking}>
        {checking ? 'Đang kiểm tra…' : 'Tôi đã chuyển khoản, kiểm tra lại'}
      </Button>
    </div>
  );
};

export const RejectModal = ({ q, open, onClose, onDone, hint, title }: { q: Quotation; open: boolean; onClose: () => void; onDone: () => void; hint?: string; title?: string }) => {
  const { dispatch } = useApp();
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const revision = q.validUntil == null;

  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      await quotationApi.reject(q.bookingId, q.id, reason);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã từ chối báo giá phiên bản ${q.version}` });
      onClose();
      onDone();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      tone="danger"
      title={title ?? `Từ chối báo giá phiên bản ${q.version}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button variant="danger" onClick={() => void submit()} disabled={saving}>
            {saving ? 'Đang gửi…' : 'Từ chối báo giá'}
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        <p>
          {hint ?? (revision
            ? 'Báo giá đã chấp nhận trước đó vẫn giữ hiệu lực. Nhân viên sẽ liên hệ để trao đổi lại phần phát sinh.'
            : 'Đơn vẫn giữ, nhân viên sẽ liên hệ để lập báo giá mới. Bạn chưa cần chuyển cọc.')}
        </p>
        <Field label="Lý do (không bắt buộc)">
          <textarea
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            rows={3}
            maxLength={1000}
            className="w-full rounded-xl border border-slate-200 bg-white p-3 text-sm text-slate-900 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none"
            placeholder="VD: Giá cao hơn dự kiến, muốn bớt vật tư"
          />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

const AcceptModal = ({ q, current, open, onClose, onDone }: { q: Quotation; current: Quotation | null; open: boolean; onClose: () => void; onDone: () => void }) => {
  const { dispatch } = useApp();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const diff = current ? q.finalAmount - current.finalAmount : null;

  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      await quotationApi.accept(q.bookingId, q.id);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã chấp nhận báo giá phiên bản ${q.version}` });
      onClose();
      onDone();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={`Chấp nhận báo giá phiên bản ${q.version}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button variant="success" icon={CheckCircle2} onClick={() => void submit()} disabled={saving}>
            {saving ? 'Đang gửi…' : 'Chấp nhận'}
          </Button>
        </>
      }
    >
      <div className="space-y-2 text-sm">
        {current && <KeyValue label={`Đang áp dụng (phiên bản ${current.version})`} value={formatVND(current.finalAmount)} />}
        <KeyValue label="Báo giá mới" value={formatVND(q.finalAmount)} strong />
        {diff != null && diff !== 0 && (
          <KeyValue label="Chênh lệch" value={`${diff > 0 ? '+' : '−'}${formatVND(Math.abs(diff))}`} tone={diff > 0 ? 'danger' : 'success'} />
        )}
        <p className="pt-1 text-slate-600">Chấp nhận thì giá chốt của đơn đổi theo bản này. Phần chênh lệch thanh toán khi quyết toán. Bạn chỉ xác nhận được một lần.</p>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

/** Lịch sử các phiên bản cũ, mở từng bản để xem chi tiết. */
const History = ({ quotes }: { quotes: Quotation[] }) => {
  const [openId, setOpenId] = useState<number | null>(null);
  return (
    <div className="space-y-2">
      <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">Các phiên bản trước</p>
      <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
        {quotes.map((q) => (
          <li key={q.id}>
            <button type="button" onClick={() => setOpenId(openId === q.id ? null : q.id)} className="flex w-full items-center gap-3 px-3 py-2.5 text-left text-sm hover:bg-slate-50">
              <span className="font-semibold text-slate-900">Phiên bản {q.version}</span>
              <Badge tone={QUOTE_STATUS[q.status].tone}>{QUOTE_STATUS[q.status].label}</Badge>
              <span className="ml-auto font-semibold tabular-nums text-slate-700">{formatVND(q.finalAmount)}</span>
              <ChevronDown className={cx('size-4 text-slate-400 transition', openId === q.id && 'rotate-180')} />
            </button>
            {openId === q.id && (
              <div className="space-y-2 px-3 pb-3">
                <QuoteMeta q={q} />
                <QuoteBody q={q} />
              </div>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
};

/**
 * Báo giá của đơn phía khách (F-03).
 * - Bản lập trước khi cọc (có hạn): hiện QR cọc; chuyển cọc là chấp nhận, chỉ có nút từ chối.
 * - Bản phát sinh sau khi cọc (không hạn): chấp nhận / từ chối một lần.
 * - Bản quyết toán (đơn đã bàn giao) xác nhận ở phần quyết toán.
 */
export const QuotationPanel = ({
  bookingId,
  bookingStatus,
  settlementPending = false,
  version = 0,
  onChanged,
}: {
  bookingId: number;
  bookingStatus: BookingStatus;
  /** Leader đã gửi quyết toán, khách chưa xác nhận: bản SENT mới nhất là bản quyết toán. */
  settlementPending?: boolean;
  /** Đổi khi phần khác của trang làm báo giá thay đổi (vd từ chối quyết toán) để tải lại. */
  version?: number;
  onChanged: () => void;
}) => {
  const quotes = useApiQuery((s) => quotationApi.list(bookingId, s), [bookingId, bookingStatus, version]);
  const [modal, setModal] = useState<'accept' | 'reject' | null>(null);

  if (quotes.error) {
    return (
      <Card>
        <Alert tone="danger" title="Chưa tải được báo giá" action={<Button size="sm" variant="secondary" icon={RefreshCw} onClick={quotes.reload}>Thử lại</Button>}>
          {errorMessage(quotes.error)}
        </Alert>
      </Card>
    );
  }
  if (!quotes.data || quotes.data.length === 0) return null;

  const all = quotes.data;
  const latest = all[0]!;
  const effective = all.find((q) => q.status === 'ACCEPTED') ?? null;
  const sent = latest.status === 'SENT';
  const preDeposit = latest.validUntil != null;
  const depositMode = sent && preDeposit && bookingStatus === 'SURVEYED_PENDING_CONFIRM';
  const settlementMode = sent && !preDeposit && (settlementPending || bookingStatus === 'PENDING_PAYMENT_OR_CLAIM');
  const revisionMode = sent && !preDeposit && !settlementMode && REVISION_STATUSES.includes(bookingStatus);
  const expired = depositMode && latest.validUntil != null && toEpoch(latest.validUntil) <= Date.now();
  // Bản phát sinh bị từ chối: bản đang áp dụng vẫn là bản ACCEPTED trước đó
  const main = latest.status === 'REJECTED' && effective ? effective : latest;
  const others = all.filter((q) => q.id !== main.id);

  const done = () => {
    quotes.reload();
    onChanged();
  };

  return (
    <Card className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <p className="flex items-center gap-2 text-base font-semibold text-slate-900">
            <FileText className="size-5 text-brand" /> Báo giá
          </p>
          <QuoteMeta q={main} />
        </div>
        <Badge tone={QUOTE_STATUS[main.status].tone}>{QUOTE_STATUS[main.status].label}</Badge>
      </div>

      {main !== latest && (
        <Alert tone="warning" title={`Bạn đã từ chối báo giá phát sinh phiên bản ${latest.version}`}>
          Báo giá phiên bản {main.version} bên dưới vẫn đang áp dụng.
        </Alert>
      )}
      {latest.status === 'REJECTED' && !effective && (
        <Alert tone="info" title="Bạn đã từ chối báo giá">Nhân viên sẽ liên hệ và gửi báo giá mới.</Alert>
      )}
      {revisionMode && (
        <Alert tone="warning" title="Có báo giá phát sinh cần bạn xác nhận">
          Nhân viên hiện trường vừa cập nhật báo giá{effective && <> (đang áp dụng {formatVND(effective.finalAmount)})</>}. Xem chi tiết rồi chấp nhận hoặc từ chối.
        </Alert>
      )}
      {settlementMode && <Alert tone="info" title="Bản quyết toán đang chờ bạn">Xem và xác nhận ở phần Quyết toán của đơn.</Alert>}

      <QuoteBody q={main} />

      {depositMode && !expired && <DepositBox bookingId={bookingId} onRefresh={done} />}
      {depositMode && expired && (
        <Alert tone="danger" title="Báo giá đã quá hạn cọc">Đơn sẽ chuyển sang hết hạn. Liên hệ MoveFlow nếu bạn vẫn muốn chuyển nhà.</Alert>
      )}

      {(depositMode || revisionMode) && !expired && (
        <div className="flex flex-wrap justify-end gap-2">
          <Button variant="secondary" icon={XCircle} onClick={() => setModal('reject')}>
            Từ chối báo giá
          </Button>
          {revisionMode && (
            <Button variant="success" icon={CheckCircle2} onClick={() => setModal('accept')}>
              Chấp nhận
            </Button>
          )}
        </div>
      )}

      {others.length > 0 && (
        <>
          <Divider />
          <History quotes={others} />
        </>
      )}

      <RejectModal key={`r-${String(modal)}`} q={latest} open={modal === 'reject'} onClose={() => setModal(null)} onDone={done} />
      <AcceptModal key={`a-${String(modal)}`} q={latest} current={effective} open={modal === 'accept'} onClose={() => setModal(null)} onDone={done} />
    </Card>
  );
};
