import { useState } from 'react';
import { ArrowLeftRight, CheckCircle2, Loader2, RefreshCw, Siren, Wrench } from 'lucide-react';
import { Alert, Badge, Button, Card, CardHeader, cx, EmptyState, Field, Input, KeyValue, Modal, PageHeader, Select, Tabs } from '@/components/ui';
import { toLocalIso } from '@/features/coordinator/components/time';
import { incidentApi, managementBookingApi, scheduleApi } from '@/features/coordinator/services/coordinatorApi';
import type { IncidentStatus, ResolveIncidentRequest, ScheduleDetail, VehicleIncident, VehicleIncidentKind } from '@/features/coordinator/services/types';
import { formatDateTime } from '@/features/customer/bookings/status';
import { useApiQuery } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';

export const KIND_LABEL: Record<VehicleIncidentKind, string> = {
  ENGINE: 'Hỏng máy',
  TIRE: 'Thủng / nổ lốp',
  ELECTRIC: 'Hỏng điện',
  BRAKE: 'Hỏng phanh',
  ACCIDENT: 'Tai nạn',
  OTHER: 'Khác',
};

const FIELD_STAGE_LABEL: Record<string, string> = {
  NOT_STARTED: 'Chưa bắt đầu',
  MATERIALS_PICKED: 'Đã nhận vật tư',
  WORKING: 'Đang bốc xếp',
  MOVING: 'Đang chạy',
  ARRIVED: 'Đã tới nơi',
  HANDED_OVER: 'Đã bàn giao',
};

const today = () => toLocalIso(new Date()).slice(0, 10);

/** Phần còn lại của chuyến: xe / người thay phải rảnh từ bây giờ tới giờ kết thúc dự kiến. */
const remainingWindow = (s: ScheduleDetail['schedule']): [string, string] => {
  const now = new Date();
  const start = new Date(s.scheduledStartAt) > now ? new Date(s.scheduledStartAt) : now;
  const end = new Date(s.scheduledEndAt) > start ? new Date(s.scheduledEndAt) : new Date(start.getTime() + 2 * 3_600_000);
  return [toLocalIso(start), toLocalIso(end)];
};

const ResolveModal = ({ incident, schedule, onClose, onDone }: { incident: VehicleIncident; schedule: ScheduleDetail['schedule']; onClose: () => void; onDone: () => void }) => {
  const { dispatch } = useApp();
  const [start, end] = remainingWindow(schedule);
  const vehicles = useApiQuery((s) => scheduleApi.availableVehicles(start, end, s), [start, end]);
  const staff = useApiQuery((s) => scheduleApi.availableStaff(start, end, s), [start, end]);
  const [vehicleId, setVehicleId] = useState('');
  const [driverId, setDriverId] = useState('');
  const [repairUntil, setRepairUntil] = useState('');
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const onTrip = new Set(schedule.vehicles.filter((v) => v.status === 'ASSIGNED').map((v) => v.vehicleId));
  const freeVehicles = (vehicles.data ?? []).filter((v) => !onTrip.has(v.id));
  const drivers = (staff.data ?? []).filter((p) => p.available && p.licenseClass);
  const currentDriver = schedule.staff.find((p) => p.status === 'ASSIGNED' && p.role === 'DRIVER' && p.vehicleId === incident.vehicleId);

  const submit = async () => {
    setSaving(true);
    setError(null);
    const body: ResolveIncidentRequest = {
      replacementVehicleId: vehicleId ? Number(vehicleId) : undefined,
      replacementDriverUserId: driverId ? Number(driverId) : undefined,
      repairUntil: repairUntil || undefined,
      note: note.trim() || undefined,
    };
    try {
      await incidentApi.resolve(incident.id, body);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã xử lý sự cố xe ${incident.licensePlate}` });
      onDone();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  const loading = !vehicles.data || !staff.data;
  return (
    <Modal
      open
      onClose={onClose}
      tone="danger"
      size="lg"
      title={`Xử lý sự cố xe ${incident.licensePlate}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button variant="danger" icon={vehicleId || driverId ? ArrowLeftRight : Wrench} onClick={() => void submit()} disabled={saving}>
            {saving ? 'Đang lưu…' : vehicleId || driverId ? 'Đổi và tiếp tục chuyến' : 'Xe sửa tại chỗ, chạy tiếp'}
          </Button>
        </>
      }
    >
      <div className="space-y-4 text-sm">
        <p className="text-slate-600">
          Xe và tài xế thay phải rảnh trong phần còn lại của chuyến ({formatDateTime(start)} → {formatDateTime(end)}). Để trống cả hai nếu xe đã sửa được tại chỗ.
        </p>
        {vehicles.error || staff.error ? (
          <Alert tone="danger" title="Không tải được xe / người còn rảnh">{errorMessage(vehicles.error ?? staff.error)}</Alert>
        ) : loading ? (
          <p className="flex items-center gap-2 text-slate-500">
            <Loader2 className="size-4 animate-spin" /> Đang tìm xe và tài xế còn rảnh…
          </p>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Xe thay thế" hint="Xe hỏng bị gỡ khỏi chuyến, tài xế chuyển sang xe mới">
              <Select value={vehicleId} onChange={(e) => setVehicleId(e.target.value)}>
                <option value="">Không đổi xe</option>
                {freeVehicles.map((v) => (
                  <option key={v.id} value={v.id}>
                    {v.licensePlate} · {v.vehicleTypeName}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Tài xế thay" hint={currentDriver ? `Đang lái: ${currentDriver.fullName}${currentDriver.leader ? ' (Leader, cờ Leader chuyển theo)' : ''}` : 'Người có bằng lái, đang rảnh'}>
              <Select value={driverId} onChange={(e) => setDriverId(e.target.value)}>
                <option value="">Không đổi tài xế</option>
                {drivers.map((p) => (
                  <option key={p.userId} value={p.userId}>
                    {p.fullName} ({p.staffCode}) · bằng {p.licenseClass}
                  </option>
                ))}
              </Select>
            </Field>
            {freeVehicles.length === 0 && <Alert tone="warning" title="Không còn xe nào rảnh trong khoảng giờ này" />}
          </div>
        )}
        <Field label="Xe hỏng nghỉ sửa tới hết ngày" hint="Tạo lịch nghỉ sửa chữa từ hôm nay; để trống nếu không cần">
          <Input type="date" min={today()} value={repairUntil} onChange={(e) => setRepairUntil(e.target.value)} />
        </Field>
        <Field label="Ghi chú">
          <Input value={note} onChange={(e) => setNote(e.target.value)} maxLength={2000} placeholder="VD: Xe 51D thay, tài xế Thịnh tới điểm xe hỏng" />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

export const IncidentDetail = ({ id, onDone }: { id: number; onDone: () => void }) => {
  const incident = useApiQuery((s) => incidentApi.get(id, s), [id]);
  const bookingId = incident.data?.bookingId;
  const schedule = useApiQuery((s) => scheduleApi.ofBooking(bookingId!, s), [bookingId], bookingId != null);
  const booking = useApiQuery((s) => managementBookingApi.get(bookingId!, s), [bookingId], bookingId != null);
  const [resolving, setResolving] = useState(false);

  if (incident.error) return <Alert tone="danger" title="Không tải được sự cố">{errorMessage(incident.error)}</Alert>;
  if (!incident.data) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải…
      </p>
    );
  }
  const i = incident.data;
  const s = schedule.data?.schedule;
  const activeVehicles = s?.vehicles.filter((v) => v.status === 'ASSIGNED') ?? [];
  const activeStaff = s?.staff.filter((p) => p.status === 'ASSIGNED') ?? [];
  const reported = i.status === 'REPORTED';

  return (
    <div className="space-y-4">
      <CardHeader
        title={`Xe ${i.licensePlate} · ${KIND_LABEL[i.kind]}`}
        subtitle={`Đơn ${booking.data?.bookingCode ?? `#${i.bookingId}`}${booking.data ? ` · ${booking.data.contactName} · ${booking.data.contactPhone}` : ''}`}
        icon={reported ? Siren : CheckCircle2}
        action={reported ? <Badge tone="danger" dot pulse>Chờ xử lý</Badge> : <Badge tone="success">Đã xử lý</Badge>}
      />
      {i.description && (
        <Alert tone={reported ? 'danger' : 'info'} title="Leader mô tả">
          {i.description}
        </Alert>
      )}
      <div className="grid gap-x-6 gap-y-1.5 text-sm sm:grid-cols-2">
        <KeyValue label="Báo lúc" value={formatDateTime(i.reportedAt)} />
        {s && <KeyValue label="Tiến độ chuyến" value={FIELD_STAGE_LABEL[s.fieldStage] ?? s.fieldStage} />}
        {s && <KeyValue label="Giờ chuyến" value={`${formatDateTime(s.scheduledStartAt)} → ${formatDateTime(s.scheduledEndAt)}`} />}
        {!reported && <KeyValue label="Xử lý lúc" value={formatDateTime(i.resolvedAt)} />}
        {i.replacementLicensePlate && <KeyValue label="Xe thay" value={i.replacementLicensePlate} strong />}
        {i.replacementDriverName && <KeyValue label="Tài xế thay" value={i.replacementDriverName} strong />}
        {i.repairUntil && <KeyValue label="Xe hỏng nghỉ sửa tới" value={i.repairUntil.split('-').reverse().join('/')} />}
        {!reported && !i.replacementVehicleId && !i.replacementDriverUserId && <KeyValue label="Cách xử lý" value="Sửa tại chỗ, chạy tiếp" />}
      </div>

      {schedule.error ? (
        <Alert tone="danger" title="Không tải được chuyến">{errorMessage(schedule.error)}</Alert>
      ) : s ? (
        <div className="grid gap-3 sm:grid-cols-2">
          <div className="rounded-xl border border-slate-200 p-3">
            <p className="mb-2 text-xs font-semibold tracking-wider text-slate-400 uppercase">Xe trên chuyến</p>
            <ul className="space-y-1 text-sm">
              {activeVehicles.map((v) => (
                <li key={v.assignmentId} className={cx('flex justify-between gap-2', v.vehicleId === i.vehicleId && reported && 'font-semibold text-rose-700')}>
                  <span>{v.licensePlate}</span>
                  <span className="text-slate-500">{v.vehicleTypeName}</span>
                </li>
              ))}
            </ul>
          </div>
          <div className="rounded-xl border border-slate-200 p-3">
            <p className="mb-2 text-xs font-semibold tracking-wider text-slate-400 uppercase">Đội đi chuyến</p>
            <ul className="space-y-1 text-sm">
              {activeStaff.map((p) => (
                <li key={p.assignmentId} className="flex justify-between gap-2">
                  <span>
                    {p.fullName}
                    {p.leader && <Badge tone="brand" className="ml-1.5">Leader</Badge>}
                  </span>
                  <span className="text-slate-500">{p.role === 'DRIVER' ? `Lái ${p.licensePlate ?? ''}` : 'Bốc xếp'}</span>
                </li>
              ))}
            </ul>
          </div>
        </div>
      ) : (
        bookingId != null &&
        !schedule.loading && <Alert tone="warning" title="Không tìm thấy chuyến của sự cố này" />
      )}

      {reported && s && (
        <div className="flex justify-end">
          <Button variant="danger" icon={ArrowLeftRight} onClick={() => setResolving(true)}>
            Xử lý sự cố
          </Button>
        </div>
      )}

      {resolving && s && (
        <ResolveModal
          incident={i}
          schedule={s}
          onClose={() => setResolving(false)}
          onDone={() => {
            setResolving(false);
            incident.reload();
            schedule.reload();
            onDone();
          }}
        />
      )}
    </div>
  );
};

/** Điều phối xử lý sự cố xe do Leader báo giữa chuyến: đổi xe, đổi tài xế, cho xe nghỉ sửa hoặc xác nhận sửa tại chỗ. */
export const IncidentModule = ({ onChanged }: { onChanged: () => void }) => {
  const [view, setView] = useState<IncidentStatus>('REPORTED');
  const list = useApiQuery((s) => incidentApi.list({ status: view, size: 50 }, s), [view]);
  const [selected, setSelected] = useState<number | null>(null);
  const items = list.data?.items ?? [];
  const current = items.some((x) => x.id === selected) ? selected : (items[0]?.id ?? null);

  return (
    <>
      <PageHeader
        eyebrow="Khẩn cấp"
        title="Sự cố xe"
        subtitle="Leader báo xe hỏng giữa chuyến. Đổi xe hoặc tài xế còn rảnh để đội tiếp tục, hoặc xác nhận đã sửa tại chỗ."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={list.reload} disabled={list.loading}>
            Làm mới
          </Button>
        }
      />
      <Tabs<IncidentStatus>
        className="mb-4"
        value={view}
        onChange={(v) => {
          setView(v);
          setSelected(null);
        }}
        tabs={[
          { id: 'REPORTED', label: 'Chờ xử lý' },
          { id: 'RESOLVED', label: 'Đã xử lý' },
        ]}
      />
      {list.error ? (
        <Alert tone="danger" title="Không tải được danh sách">{errorMessage(list.error)}</Alert>
      ) : !list.data ? (
        <Card className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải…
        </Card>
      ) : items.length === 0 ? (
        <Card>
          <EmptyState icon={Siren} title={view === 'REPORTED' ? 'Không có sự cố nào đang chờ xử lý' : 'Chưa có sự cố đã xử lý'} />
        </Card>
      ) : (
        <div className="grid gap-4 lg:grid-cols-[320px_1fr] lg:items-start">
          <Card padded={false}>
            <ul className="divide-y divide-slate-100">
              {items.map((x) => (
                <li key={x.id}>
                  <button type="button" onClick={() => setSelected(x.id)} className={cx('w-full px-4 py-3 text-left text-sm hover:bg-slate-50', current === x.id && 'bg-brand/5')}>
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-slate-900">{x.licensePlate}</span>
                      <span className="text-xs text-slate-500">{KIND_LABEL[x.kind]}</span>
                    </div>
                    <p className="text-xs text-slate-500">Báo {formatDateTime(x.reportedAt)}</p>
                  </button>
                </li>
              ))}
            </ul>
          </Card>
          <Card>
            {current != null && (
              <IncidentDetail
                key={current}
                id={current}
                onDone={() => {
                  list.reload();
                  onChanged();
                }}
              />
            )}
          </Card>
        </div>
      )}
    </>
  );
};
