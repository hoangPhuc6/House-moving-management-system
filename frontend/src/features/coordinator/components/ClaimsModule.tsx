import { useState } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, ExternalLink, FileWarning, Loader2, Lock, RefreshCw, Scale, Search, XCircle } from 'lucide-react';
import { Alert, Badge, Button, Card, CardHeader, cx, EmptyState, Field, Input, KeyValue, Modal, NumberStepper, PageHeader, Tabs } from '@/components/ui';
import { managementBookingApi, managementClaimApi } from '@/features/coordinator/services/coordinatorApi';
import { CLAIM_STATUS, Evidence } from '@/features/customer/bookings/ClaimPanel';
import { BOOKING_STATUS, formatDateTime } from '@/features/customer/bookings/status';
import type { Claim, ClaimStatus } from '@/features/customer/services/types';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';
import { useApp } from '@/services/store/AppStore';

const VIEWS: { id: ClaimStatus; label: string }[] = [
  { id: 'OPEN', label: 'Chờ tiếp nhận' },
  { id: 'INVESTIGATING', label: 'Đang xử lý' },
  { id: 'PENDING_APPROVAL', label: 'Chờ Admin duyệt' },
  { id: 'APPROVED', label: 'Đã duyệt' },
  { id: 'REJECTED', label: 'Đã từ chối' },
];

const ProposeModal = ({ claim, onClose, onDone }: { claim: Claim; onClose: () => void; onDone: (c: Claim) => void }) => {
  const [amount, setAmount] = useState(0);
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      onDone(await managementClaimApi.propose(claim.id, amount, note));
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
      title={`Đề xuất tiền đền · ${claim.bookingCode}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button icon={Scale} onClick={() => void submit()} disabled={saving || !note.trim()}>
            {saving ? 'Đang gửi…' : 'Gửi Admin duyệt'}
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        <Field label="Số tiền đền đề xuất" hint="0 đ = công nhận khiếu nại nhưng không đền tiền. Tiền đền không trừ vào giá chốt của đơn.">
          <NumberStepper value={amount} onChange={setAmount} min={0} max={1_000_000_000} step={50_000} suffix="đ" />
        </Field>
        <Field label="Căn cứ đề xuất (Admin và khách xem được)">
          <Input value={note} onChange={(e) => setNote(e.target.value)} maxLength={2000} placeholder="VD: Ảnh lúc bốc cho thấy tủ còn nguyên, ảnh lúc giao bị nứt kính" />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

const RejectModal = ({ claim, onClose, onDone }: { claim: Claim; onClose: () => void; onDone: (c: Claim) => void }) => {
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      onDone(await managementClaimApi.reject(claim.id, note));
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
      tone="danger"
      title={`Từ chối khiếu nại · ${claim.bookingCode}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button variant="danger" icon={XCircle} onClick={() => void submit()} disabled={saving || !note.trim()}>
            {saving ? 'Đang lưu…' : 'Từ chối'}
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        <Field label="Lý do (khách xem được)">
          <Input value={note} onChange={(e) => setNote(e.target.value)} maxLength={2000} placeholder="VD: Ảnh lúc bốc đồ đã có vết nứt này" />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

/** Đơn gốc để đối chiếu: trạng thái, giá chốt, lộ trình, link sang chi tiết đơn (ảnh lúc bốc / giao nằm ở đó). */
const BookingRecord = ({ bookingId }: { bookingId: number }) => {
  const booking = useApiQuery((s) => managementBookingApi.get(bookingId, s), [bookingId]);
  const b = booking.data;
  return (
    <Card>
      <CardHeader
        title="Hồ sơ đơn gốc"
        icon={Lock}
        action={
          <Link to={`${ROUTES.coordinator.orderDetail(bookingId)}?tab=log`} className="inline-flex items-center gap-1 text-sm font-semibold text-brand hover:underline">
            Mở đơn <ExternalLink className="size-3.5" />
          </Link>
        }
      />
      {booking.error ? (
        <Alert tone="danger" title={errorMessage(booking.error)} />
      ) : !b ? (
        <p className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải…
        </p>
      ) : (
        <div className="space-y-1.5 text-sm">
          <KeyValue label="Mã đơn" value={b.bookingCode} />
          <KeyValue label="Trạng thái" value={<Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>} />
          <KeyValue label="Khách" value={`${b.contactName} · ${b.contactPhone}`} />
          <KeyValue label="Giá chốt" value={b.finalAmount != null ? formatVND(Number(b.finalAmount)) : '—'} strong />
          {b.route && <KeyValue label="Lộ trình" value={`${b.route.pickupWard} → ${b.route.dropoffWard}`} />}
          <KeyValue label="Giờ đi" value={formatDateTime(b.desiredStartAt)} />
        </div>
      )}
    </Card>
  );
};

const ClaimDetail = ({ id, onChanged }: { id: number; onChanged: () => void }) => {
  const { dispatch } = useApp();
  const claim = useApiQuery((s) => managementClaimApi.get(id, s), [id]);
  const [modal, setModal] = useState<'propose' | 'reject' | null>(null);
  const [busy, setBusy] = useState(false);
  const done = (c: Claim, message: string) => {
    setModal(null);
    dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
    claim.reload();
    onChanged();
    return c;
  };
  const investigate = async () => {
    setBusy(true);
    try {
      done(await managementClaimApi.investigate(id), 'Đã nhận xử lý khiếu nại');
    } catch (e) {
      dispatch({ type: 'PUSH_TOAST', tone: 'danger', message: errorMessage(e) });
    } finally {
      setBusy(false);
    }
  };

  if (claim.error) return <Alert tone="danger" title="Không tải được khiếu nại">{errorMessage(claim.error)}</Alert>;
  if (!claim.data) {
    return (
      <Card className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải…
      </Card>
    );
  }
  const c = claim.data;
  const images = c.attachments;

  return (
    <div className="space-y-4">
      <Card>
        <CardHeader title={`Khiếu nại đơn ${c.bookingCode}`} subtitle={`Gửi ${formatDateTime(c.createdAt)}${c.reportedByName ? ` bởi ${c.reportedByName}` : ''}`} icon={FileWarning} action={<Badge tone={CLAIM_STATUS[c.status].tone}>{CLAIM_STATUS[c.status].label}</Badge>} />
        <p className="text-sm whitespace-pre-line text-slate-700">{c.description}</p>
        <p className="mt-4 mb-2 text-xs font-semibold tracking-wider text-slate-400 uppercase">Minh chứng của khách ({images.length})</p>
        {images.length === 0 ? (
          <p className="text-sm text-slate-400">Khách chưa gửi ảnh / video.</p>
        ) : (
          <ul className="grid grid-cols-3 gap-2 sm:grid-cols-5">
            {images.map((a) => (
              <Evidence key={a.id} a={a} />
            ))}
          </ul>
        )}
      </Card>

      <div className="grid gap-4 lg:grid-cols-2">
        <BookingRecord bookingId={c.bookingId} />
        <Card>
          <CardHeader title="Xử lý khiếu nại" icon={Scale} />
          {c.status === 'OPEN' && (
            <>
              <p className="text-sm text-slate-600">Nhận xử lý để bắt đầu đối chiếu với ảnh lúc bốc và lúc giao, rồi đề xuất tiền đền hoặc từ chối.</p>
              <div className="mt-3 flex flex-wrap gap-2">
                <Button icon={Search} onClick={() => void investigate()} disabled={busy}>
                  Nhận xử lý
                </Button>
                <Button variant="danger" icon={XCircle} onClick={() => setModal('reject')}>
                  Từ chối
                </Button>
              </div>
            </>
          )}
          {c.status === 'INVESTIGATING' && (
            <>
              <p className="text-sm text-slate-600">Đối chiếu xong thì đề xuất số tiền đền để Admin duyệt chi, hoặc từ chối nếu khiếu nại không hợp lệ.</p>
              <div className="mt-3 flex flex-wrap gap-2">
                <Button icon={Scale} onClick={() => setModal('propose')}>
                  Đề xuất tiền đền
                </Button>
                <Button variant="danger" icon={XCircle} onClick={() => setModal('reject')}>
                  Từ chối
                </Button>
              </div>
            </>
          )}
          {c.status === 'PENDING_APPROVAL' && (
            <Alert tone="warning" title={`Đã đề xuất${c.agreedAmount != null ? ` ${formatVND(Number(c.agreedAmount))}` : ''}, chờ Admin duyệt chi`}>
              {c.handlingNote}
            </Alert>
          )}
          {c.status === 'APPROVED' && (
            <Alert tone="success" icon={CheckCircle2} title={`Đã duyệt đền ${formatVND(Number(c.agreedAmount ?? 0))}${c.approvedByName ? ` · ${c.approvedByName}` : ''}`}>
              {c.handlingNote}
              {c.resolvedAt && <span className="mt-1 block text-xs">Lúc {formatDateTime(c.resolvedAt)}</span>}
            </Alert>
          )}
          {c.status === 'REJECTED' && (
            <Alert tone="danger" title="Đã từ chối khiếu nại">
              {c.handlingNote}
              {c.resolvedAt && <span className="mt-1 block text-xs">Lúc {formatDateTime(c.resolvedAt)}</span>}
            </Alert>
          )}
        </Card>
      </div>

      {modal === 'propose' && <ProposeModal claim={c} onClose={() => setModal(null)} onDone={(x) => done(x, 'Đã gửi đề xuất cho Admin duyệt')} />}
      {modal === 'reject' && <RejectModal claim={c} onClose={() => setModal(null)} onDone={(x) => done(x, 'Đã từ chối khiếu nại')} />}
    </div>
  );
};

/** Điều phối tiếp nhận khiếu nại của khách (gói trọn gói, trong 48 giờ sau khi xác nhận quyết toán), đối chiếu, đề xuất tiền đền. */
export const ClaimsModule = ({ query }: { query: string }) => {
  const [view, setView] = useState<ClaimStatus>('OPEN');
  const [local, setLocal] = useState('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const keyword = useDebounced(local || query, 400);
  const list = useApiQuery((s) => managementClaimApi.list({ status: view, keyword, from, to, size: 50 }, s), [view, keyword, from, to]);
  const [selected, setSelected] = useState<number | null>(null);
  const items = list.data?.items ?? [];
  const current = items.some((x) => x.id === selected) ? selected : (items[0]?.id ?? null);

  return (
    <>
      <PageHeader
        eyebrow="Sau chuyển nhà"
        title="Khiếu nại"
        subtitle="Khách gửi khiếu nại kèm ảnh / video trong 48 giờ sau khi xác nhận quyết toán. Nhận xử lý, đối chiếu ảnh lúc bốc và lúc giao, rồi đề xuất tiền đền để Admin duyệt."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={list.reload} disabled={list.loading}>
            Làm mới
          </Button>
        }
      />
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <Tabs<ClaimStatus>
          value={view}
          onChange={(v) => {
            setView(v);
            setSelected(null);
          }}
          tabs={VIEWS}
        />
        <div className="flex flex-wrap items-center gap-2 text-sm text-slate-500">
          <span className="shrink-0">Gửi từ</span>
          <Input type="date" value={from} max={to || undefined} onChange={(e) => setFrom(e.target.value)} className="w-40" aria-label="Gửi từ ngày" />
          <span>đến</span>
          <Input type="date" value={to} min={from || undefined} onChange={(e) => setTo(e.target.value)} className="w-40" aria-label="Gửi đến ngày" />
          <div className="relative w-full sm:w-56">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-slate-400" />
            <Input value={local} onChange={(e) => setLocal(e.target.value)} placeholder="Mã đơn" className="pl-9" />
          </div>
        </div>
      </div>
      {list.error ? (
        <Alert tone="danger" title="Không tải được danh sách">{errorMessage(list.error)}</Alert>
      ) : !list.data ? (
        <Card className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải…
        </Card>
      ) : items.length === 0 ? (
        <Card>
          <EmptyState icon={FileWarning} title="Không có khiếu nại nào ở mục này" />
        </Card>
      ) : (
        <div className="grid gap-4 lg:grid-cols-[300px_1fr] lg:items-start">
          <Card padded={false}>
            <ul className="divide-y divide-slate-100">
              {items.map((c) => (
                <li key={c.id}>
                  <button type="button" onClick={() => setSelected(c.id)} className={cx('w-full px-4 py-3 text-left text-sm hover:bg-slate-50', current === c.id && 'bg-brand/5')}>
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-slate-900">{c.bookingCode}</span>
                      <span className="text-xs text-slate-500">{c.attachments.length} tệp</span>
                    </div>
                    <p className="truncate text-xs text-slate-500">{c.description}</p>
                    <p className="text-xs text-slate-400">{formatDateTime(c.createdAt)}</p>
                  </button>
                </li>
              ))}
            </ul>
          </Card>
          {current != null && <ClaimDetail key={current} id={current} onChanged={list.reload} />}
        </div>
      )}
    </>
  );
};
