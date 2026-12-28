import { useEffect, useRef, useState } from 'react';
import { CheckCircle2, ClipboardCheck, Loader2, PackageCheck, RefreshCw, Timer, Wallet, XCircle } from 'lucide-react';
import { Alert, Badge, Button, Card, Divider, KeyValue, Modal } from '@/components/ui';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';
import { useApiQuery } from '@/hooks/useApiQuery';
import { usePolicies } from '@/hooks/usePolicies';
import { useApp } from '@/services/store/AppStore';
import type { BookingStatus, FieldStage, Settlement } from '@/features/customer/services/types';
import { settlementApi } from '@/features/customer/services/settlementApi';
import { paymentApi } from '@/features/customer/services/paymentApi';
import { QuoteBody, QuoteMeta, RejectModal } from './QuotationPanel';
import { TransferDetails } from './TransferDetails';
import { formatDateTime } from './status';

const STAGE_LABEL: Record<FieldStage, string> = {
  NOT_STARTED: 'Chưa bắt đầu',
  MATERIALS_PICKED: 'Đã nhận vật tư',
  WORKING: 'Đang đóng gói, bốc xếp',
  MOVING: 'Đang chở hàng',
  ARRIVED: 'Đã tới điểm đến',
  HANDED_OVER: 'Đã bàn giao',
};

/** Đơn có lịch vận chuyển và có thể đã gửi quyết toán. */
export const SETTLEMENT_STATUSES: BookingStatus[] = ['IN_TRANSIT', 'PENDING_PAYMENT_OR_CLAIM', 'COMPLETED'];

const ConfirmModal = ({ bookingId, s, open, onClose, onDone }: { bookingId: number; s: Settlement; open: boolean; onClose: () => void; onDone: () => void }) => {
  const { dispatch } = useApp();
  const { claimWindowHours } = usePolicies();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      await settlementApi.confirm(bookingId);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã xác nhận quyết toán' });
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
      title="Xác nhận quyết toán và bàn giao?"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button variant="success" icon={CheckCircle2} onClick={() => void submit()} disabled={saving}>
            {saving ? 'Đang gửi…' : 'Xác nhận'}
          </Button>
        </>
      }
    >
      <div className="space-y-2 text-sm">
        <KeyValue label="Tổng theo quyết toán" value={formatVND(s.quotation.finalAmount)} />
        {s.waitFee > 0 && <KeyValue label="Phí chờ" value={formatVND(s.waitFee)} />}
        <KeyValue label="Đã cọc" value={`−${formatVND(s.depositAmount)}`} />
        <KeyValue label="Còn phải trả" value={formatVND(Math.max(0, s.amountDue))} strong />
        <p className="pt-1 text-slate-600">
          Bạn xác nhận đã nhận đủ đồ và đồng ý số tiền trên. Chỉ xác nhận được một lần; sau đó bạn thanh toán phần còn lại.
          Đơn trọn gói được khiếu nại trong {claimWindowHours} giờ kể từ lúc xác nhận.
        </p>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

/** Chu kỳ tự hỏi lại xem tiền đã về chưa, trong lúc khách còn nợ. */
const FINAL_POLL_MS = 4_000;

/** Thanh toán phần còn lại sau khi khách xác nhận quyết toán (P-07). */
const FinalPayment = ({ bookingId, version, onPaid }: { bookingId: number; version: number; onPaid: () => void }) => {
  const { dispatch } = useApp();
  const info = useApiQuery((s) => paymentApi.finalInfo(bookingId, s), [bookingId, version]);
  const payments = useApiQuery((s) => paymentApi.listByBooking(bookingId, s), [bookingId, version]);
  const pending = payments.data?.filter((p) => p.paymentType === 'FINAL' && p.status === 'PENDING') ?? [];
  const refresh = () => {
    info.reload();
    payments.reload();
  };

  const waiting = info.data !== null && info.data.open && info.data.remaining > 0;
  // Số đã báo cho khách: tránh báo hai lần khi trang đang tải lại
  const seenPaid = useRef(0);
  seenPaid.current = Math.max(seenPaid.current, info.data?.finalPaid ?? 0);
  const poll = async () => {
    try {
      const finals = (await paymentApi.listByBooking(bookingId)).filter((p) => p.paymentType === 'FINAL');
      const paid = finals.filter((p) => p.status === 'SUCCESS').reduce((sum, p) => sum + p.amount, 0);
      if (paid > seenPaid.current) {
        dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã nhận thanh toán ${formatVND(paid - seenPaid.current)}.` });
        seenPaid.current = paid;
        onPaid();
      } else if (finals.filter((p) => p.status === 'PENDING').length !== pending.length) {
        payments.reload();
      }
    } catch {
      // Mất mạng thoáng qua: lần hỏi sau thử lại
    }
  };
  const pollRef = useRef(poll);
  pollRef.current = poll;
  useEffect(() => {
    if (!waiting) return undefined;
    const t = window.setInterval(() => {
      if (!document.hidden) void pollRef.current();
    }, FINAL_POLL_MS);
    return () => window.clearInterval(t);
  }, [waiting]);

  if (info.error) {
    return (
      <Alert tone="danger" title="Chưa tải được thông tin thanh toán" action={<Button size="sm" variant="secondary" icon={RefreshCw} onClick={info.reload}>Thử lại</Button>}>
        {errorMessage(info.error)}
      </Alert>
    );
  }
  if (!info.data) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải thông tin thanh toán…
      </p>
    );
  }
  const f = info.data;
  const paidUp = f.remaining <= 0;

  return (
    <div className="space-y-3">
      <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
        <Wallet className="size-4 text-brand" /> Thanh toán phần còn lại
      </p>
      <div className="space-y-1">
        <KeyValue label="Giá chốt" value={formatVND(f.finalAmount)} />
        {f.waitFee > 0 && <KeyValue label="Phí chờ" value={formatVND(f.waitFee)} />}
        <KeyValue label="Cọc đã trả" value={`−${formatVND(f.depositPaid)}`} />
        {f.finalPaid > 0 && <KeyValue label="Đã thanh toán" value={`−${formatVND(f.finalPaid)}`} tone="success" />}
        <KeyValue label="Còn phải trả" value={formatVND(f.remaining)} strong />
      </div>
      {f.amountDue < 0 && <Alert tone="info" title="Cọc nhiều hơn số phải trả">MoveFlow trả lại {formatVND(-f.amountDue)}, xem ở mục "Tiền MoveFlow trả bạn".</Alert>}

      {paidUp ? (
        f.bookingStatus === 'COMPLETED' ? (
          <Alert tone="success" title="Đã thanh toán đủ, đơn hoàn tất" />
        ) : (
          <Alert tone="success" icon={PackageCheck} title="Đã thanh toán đủ">
            {f.slipRequired && !f.slipReturned ? 'Đơn hoàn tất khi đội ngũ trả xong vật tư về kho.' : 'Đơn sẽ chuyển hoàn tất trong giây lát.'}
          </Alert>
        )
      ) : !f.open ? (
        <Alert tone="info" title="Chưa mở thanh toán">{f.closedReason}</Alert>
      ) : (
        <div className="space-y-3 rounded-2xl border border-brand/30 bg-brand/5 p-4">
          <TransferDetails
            amount={f.remaining}
            amountLabel="Số tiền cần chuyển"
            paymentCode={f.paymentCode}
            bankCode={f.bankCode}
            accountNumber={f.accountNumber}
            accountName={f.accountName}
            qrUrl={f.qrUrl}
          />
          <p className="text-xs text-slate-600">Ghi đúng nội dung thì hệ thống tự xác nhận, trang này tự cập nhật. Chuyển thiếu thì mã QR đổi sang số còn lại, chuyển dư thì MoveFlow hoàn phần dư. Bạn cũng có thể trả tiền mặt cho đội ngũ, MoveFlow ghi nhận rồi cập nhật số còn lại.</p>
        </div>
      )}
      {pending.length > 0 && (
        <Alert tone="info" title={`Đã ghi nhận ${formatVND(pending.reduce((sum, p) => sum + p.amount, 0))} đang chờ xác nhận`}>
          Bạn không cần chuyển thêm cho khoản này.
        </Alert>
      )}
      {!paidUp && (
        <Button variant="secondary" size="sm" icon={RefreshCw} onClick={refresh} disabled={info.loading || payments.loading}>
          Tôi đã thanh toán, kiểm tra lại
        </Button>
      )}
    </div>
  );
};

/**
 * Quyết toán của khách (F-05, D-07): Leader gửi bản quyết toán khi tới nơi; khách xác nhận một lần (chấp nhận luôn
 * bản đang chờ nếu có) hoặc từ chối để Leader gửi lại. Sau khi xác nhận thì thanh toán phần còn lại.
 */
export const SettlementPanel = ({
  bookingId,
  bookingStatus,
  settlement,
  version,
  onChanged,
}: {
  bookingId: number;
  bookingStatus: BookingStatus;
  settlement: { data: Settlement | null; error: unknown; reload: () => void };
  version: number;
  onChanged: () => void;
}) => {
  const [modal, setModal] = useState<'confirm' | 'reject' | null>(null);
  const s = settlement.data;

  if (settlement.error) {
    return (
      <Card>
        <Alert tone="danger" title="Chưa tải được quyết toán" action={<Button size="sm" variant="secondary" icon={RefreshCw} onClick={settlement.reload}>Thử lại</Button>}>
          {errorMessage(settlement.error)}
        </Alert>
      </Card>
    );
  }
  if (!s) return null;
  // Đang chuyển mà Leader chưa gửi: chỉ báo bước hiện trường
  if (!s.sent && !s.confirmed) {
    return bookingStatus === 'IN_TRANSIT' && s.fieldStage ? (
      <Card className="flex items-center justify-between gap-3">
        <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
          <ClipboardCheck className="size-5 text-brand" /> Quyết toán
        </p>
        <Badge tone="info">{STAGE_LABEL[s.fieldStage]} • chưa gửi quyết toán</Badge>
      </Card>
    ) : null;
  }

  const canConfirm = !s.confirmed && !s.rejected && !s.waitRunning;

  return (
    <Card className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <p className="flex items-center gap-2 text-base font-semibold text-slate-900">
            <ClipboardCheck className="size-5 text-brand" /> Quyết toán
          </p>
          <QuoteMeta q={s.quotation} />
        </div>
        {s.confirmed ? (
          <Badge tone="success">Đã xác nhận {formatDateTime(s.handoverConfirmedAt)}</Badge>
        ) : s.rejected ? (
          <Badge tone="danger">Bạn đã từ chối</Badge>
        ) : (
          <Badge tone="brand">Chờ bạn xác nhận</Badge>
        )}
      </div>

      {!s.confirmed && !s.rejected && (
        <Alert tone="info" title="Đội ngũ đã gửi quyết toán">
          {s.pendingAcceptance
            ? 'Số tiền có thay đổi so với báo giá trước. Kiểm tra từng khoản rồi xác nhận, hoặc từ chối để trao đổi lại.'
            : 'Không có thay đổi so với báo giá đã chốt. Kiểm tra rồi xác nhận để bàn giao.'}
        </Alert>
      )}
      {s.rejected && <Alert tone="warning" title="Chờ đội ngũ gửi lại quyết toán">Bạn đã từ chối bản quyết toán. Leader sẽ trao đổi và gửi bản mới.</Alert>}
      {s.waitRunning && !s.confirmed && (
        <Alert tone="warning" icon={Timer} title="Đồng hồ chờ đang chạy">Leader cần dừng đồng hồ chờ để chốt phí chờ trước khi bạn xác nhận.</Alert>
      )}

      <QuoteBody q={s.quotation} />
      <div className="space-y-1 rounded-xl bg-slate-50 px-3 py-2">
        {s.waitFee > 0 && <KeyValue label="Phí chờ" value={formatVND(s.waitFee)} />}
        <KeyValue label="Đã cọc" value={`−${formatVND(s.depositAmount)}`} />
        <KeyValue label="Còn phải trả" value={formatVND(Math.max(0, s.amountDue))} strong />
      </div>

      {!s.confirmed && (
        <div className="flex flex-wrap justify-end gap-2">
          {s.pendingAcceptance && !s.rejected && (
            <Button variant="secondary" icon={XCircle} onClick={() => setModal('reject')}>
              Từ chối
            </Button>
          )}
          <Button variant="success" icon={CheckCircle2} onClick={() => setModal('confirm')} disabled={!canConfirm}>
            Xác nhận quyết toán
          </Button>
        </div>
      )}

      {s.confirmed && (
        <>
          <Divider />
          <FinalPayment bookingId={bookingId} version={version} onPaid={onChanged} />
        </>
      )}

      <ConfirmModal key={`c-${String(modal)}`} bookingId={bookingId} s={s} open={modal === 'confirm'} onClose={() => setModal(null)} onDone={onChanged} />
      <RejectModal
        key={`r-${String(modal)}`}
        q={s.quotation}
        title="Từ chối bản quyết toán?"
        hint="Chưa bàn giao theo bản này. Leader sẽ trao đổi với bạn và gửi lại bản quyết toán mới."
        open={modal === 'reject'}
        onClose={() => setModal(null)}
        onDone={onChanged}
      />
    </Card>
  );
};
