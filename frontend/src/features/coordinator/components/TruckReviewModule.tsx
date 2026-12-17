import { useState } from 'react';
import { CheckCircle2, Loader2, RefreshCw, Truck, Users, XCircle } from 'lucide-react';
import { Alert, Badge, Button, Card, EmptyState, Field, KeyValue, Modal, PageHeader, cx } from '@/components/ui';
import { PriceBreakdown } from '@/features/customer/booking/PriceBreakdown';
import { formatDateTime } from '@/features/customer/bookings/status';
import { managementBookingApi, scheduleApi } from '@/features/coordinator/services/coordinatorApi';
import type { BookingDetailResponse } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { addHours } from './time';

/** Đối chiếu xe và người còn rảnh trong khung giờ khách thuê. */
const Capacity = ({ booking }: { booking: BookingDetailResponse }) => {
  const start = booking.desiredStartAt;
  const end = addHours(start, Number(booking.rentalHours ?? 2));
  const vehicles = useApiQuery((s) => scheduleApi.availableVehicles(start, end, s), [start, end]);
  const staff = useApiQuery((s) => scheduleApi.availableStaff(start, end, s), [start, end]);
  const workers = Number(booking.priceEstimate?.basis?.workers ?? 0);

  if (vehicles.error || staff.error) return <Alert tone="danger" title="Không kiểm được nguồn lực">{errorMessage(vehicles.error ?? staff.error)}</Alert>;
  if (!vehicles.data || !staff.data) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang kiểm xe và người rảnh…
      </p>
    );
  }
  const freeStaff = staff.data.filter((x) => x.available);
  const drivers = freeStaff.filter((x) => x.licenseClass);
  const rows = booking.vehicles.map((v) => {
    const free = vehicles.data!.filter((x) => x.vehicleTypeId === v.vehicleTypeId).length;
    return { ...v, free, ok: free >= v.quantity };
  });
  const totalVehicles = booking.vehicles.reduce((n, v) => n + v.quantity, 0);
  const staffOk = freeStaff.length >= workers && drivers.length >= totalVehicles;
  const allOk = rows.every((r) => r.ok) && staffOk;

  return (
    <div className="space-y-2">
      <p className="text-xs text-slate-500">
        Khung giờ {formatDateTime(start)} → {formatDateTime(end)}
      </p>
      <ul className="space-y-1.5 text-sm">
        {rows.map((r) => (
          <li key={r.id} className="flex items-center justify-between gap-2 rounded-lg bg-slate-50 px-3 py-2">
            <span className="flex items-center gap-2">
              <Truck className="size-4 text-slate-400" /> {r.vehicleTypeName} × {r.quantity}
            </span>
            <Badge tone={r.ok ? 'success' : 'danger'}>Rảnh {r.free}</Badge>
          </li>
        ))}
        <li className="flex items-center justify-between gap-2 rounded-lg bg-slate-50 px-3 py-2">
          <span className="flex items-center gap-2">
            <Users className="size-4 text-slate-400" /> Cần {workers || '—'} người (gồm {totalVehicles} tài xế)
          </span>
          <Badge tone={staffOk ? 'success' : 'danger'}>
            Rảnh {freeStaff.length} • {drivers.length} có bằng lái
          </Badge>
        </li>
      </ul>
      {!allOk && <Alert tone="warning" title="Khung giờ này đang thiếu nguồn lực">Duyệt thì vẫn phải xếp đủ xe và người sau khi khách cọc; cân nhắc từ chối hoặc liên hệ khách đổi giờ.</Alert>}
    </div>
  );
};

const ReviewModal = ({ booking, decision, onClose, onDone }: { booking: BookingDetailResponse; decision: 'APPROVE' | 'REJECT'; onClose: () => void; onDone: () => void }) => {
  const { dispatch } = useApp();
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const approve = decision === 'APPROVE';

  const submit = async () => {
    if (!approve && !reason.trim()) {
      setError('Nhập lý do từ chối (khách sẽ thấy)');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await managementBookingApi.review(booking.id, decision, reason);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: approve ? `Đã duyệt ${booking.bookingCode}, hệ thống đã gửi báo giá cho khách` : `Đã từ chối ${booking.bookingCode}` });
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
      open
      onClose={onClose}
      tone={approve ? undefined : 'danger'}
      title={`${approve ? 'Duyệt' : 'Từ chối'} đơn ${booking.bookingCode}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button variant={approve ? 'success' : 'danger'} onClick={() => void submit()} disabled={saving}>
            {saving ? 'Đang gửi…' : approve ? 'Duyệt và gửi báo giá' : 'Từ chối đơn'}
          </Button>
        </>
      }
    >
      <div className="space-y-3 text-sm">
        <p className="text-slate-600">
          {approve
            ? 'Bạn xác nhận khung giờ này còn xe và người. Hệ thống lập báo giá theo bảng giá hiện tại và gửi khách để chuyển cọc.'
            : 'Đơn chuyển sang đã hủy. Khách chưa cọc nên không mất phí.'}
        </p>
        <Field label={approve ? 'Ghi chú (không bắt buộc)' : 'Lý do từ chối *'}>
          <textarea
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            rows={3}
            maxLength={500}
            className="w-full rounded-xl border border-slate-200 bg-white p-3 text-sm text-slate-900 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none"
            placeholder={approve ? '' : 'VD: Khung giờ này đã hết xe 2 tấn'}
          />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

export const TruckReviewDetail = ({ id, onDone }: { id: number; onDone: () => void }) => {
  const booking = useApiQuery((s) => managementBookingApi.get(id, s), [id]);
  const [decision, setDecision] = useState<'APPROVE' | 'REJECT' | null>(null);
  if (booking.error) return <Alert tone="danger" title="Không tải được đơn">{errorMessage(booking.error)}</Alert>;
  const b = booking.data;
  if (!b) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải đơn…
      </p>
    );
  }
  const r = b.route;
  return (
    <div className="space-y-4">
      <div>
        <p className="text-lg font-bold text-slate-900">{b.bookingCode}</p>
        <p className="text-xs text-slate-500">
          Đặt {formatDateTime(b.createdAt)} • {b.contactName} • {b.contactPhone}
        </p>
      </div>
      <div className="space-y-1 text-sm">
        <KeyValue label="Bắt đầu" value={formatDateTime(b.desiredStartAt)} />
        <KeyValue label="Thuê" value={`${String(b.rentalHours ?? '—').replace('.', ',')} giờ`} />
        {r && (
          <>
            <KeyValue label="Điểm đi" value={<span className="text-right">{r.pickupAddress}</span>} />
            <KeyValue label="Điểm đến" value={<span className="text-right">{r.dropoffAddress}</span>} />
            {r.estimatedDistanceKm != null && <KeyValue label="Quãng đường" value={`~${r.estimatedDistanceKm} km`} />}
          </>
        )}
      </div>
      {b.note && <p className="whitespace-pre-line rounded-xl border border-slate-200 px-3 py-2 text-xs text-slate-600">{b.note}</p>}
      <Capacity booking={b} />
      {b.priceEstimate && (
        <div className="border-t border-slate-100 pt-3">
          <PriceBreakdown result={b.priceEstimate} />
        </div>
      )}
      {b.status === 'PENDING_REVIEW' ? (
        <div className="flex flex-wrap justify-end gap-2">
          <Button variant="secondary" icon={XCircle} onClick={() => setDecision('REJECT')}>
            Từ chối
          </Button>
          <Button variant="success" icon={CheckCircle2} onClick={() => setDecision('APPROVE')}>
            Duyệt
          </Button>
        </div>
      ) : (
        <Alert tone="info" title="Đơn đã được xử lý" />
      )}
      {decision && (
        <ReviewModal
          booking={b}
          decision={decision}
          onClose={() => setDecision(null)}
          onDone={() => {
            booking.reload();
            onDone();
          }}
        />
      )}
    </div>
  );
};

/** Điều phối duyệt đơn chỉ thuê xe (F-08): kiểm còn xe và người cho khung giờ khách chọn rồi duyệt / từ chối. */
export const TruckReviewModule = () => {
  const list = useApiQuery((s) => managementBookingApi.list({ status: 'PENDING_REVIEW', serviceMode: 'TRUCK_ONLY', size: 50 }, s), []);
  const [selected, setSelected] = useState<number | null>(null);
  const items = list.data?.items ?? [];
  const current = selected ?? items[0]?.id ?? null;

  return (
    <>
      <PageHeader
        eyebrow="Thuê xe"
        title="Duyệt đơn thuê xe"
        subtitle="Khách đặt thuê xe thấy giá ngay. Kiểm còn xe và người cho khung giờ đó rồi duyệt để hệ thống gửi báo giá chính thức."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={list.reload} disabled={list.loading}>
            Làm mới
          </Button>
        }
      />
      {list.error ? (
        <Alert tone="danger" title="Không tải được danh sách">{errorMessage(list.error)}</Alert>
      ) : !list.data ? (
        <Card className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải…
        </Card>
      ) : items.length === 0 ? (
        <Card>
          <EmptyState icon={Truck} title="Không có đơn thuê xe chờ duyệt" />
        </Card>
      ) : (
        <div className="grid gap-4 lg:grid-cols-[320px_1fr] lg:items-start">
          <Card padded={false}>
            <ul className="divide-y divide-slate-100">
              {items.map((b) => (
                <li key={b.id}>
                  <button type="button" onClick={() => setSelected(b.id)} className={cx('w-full px-4 py-3 text-left text-sm hover:bg-slate-50', current === b.id && 'bg-brand/5')}>
                    <p className="font-semibold text-slate-900">{b.bookingCode}</p>
                    <p className="text-xs text-slate-500">
                      {formatDateTime(b.desiredStartAt)} • {String(b.rentalHours ?? '—').replace('.', ',')} giờ
                    </p>
                    <p className="truncate text-xs text-slate-500">{b.pickupAddress}</p>
                  </button>
                </li>
              ))}
            </ul>
          </Card>
          <Card>{current != null && <TruckReviewDetail key={current} id={current} onDone={list.reload} />}</Card>
        </div>
      )}
    </>
  );
};
