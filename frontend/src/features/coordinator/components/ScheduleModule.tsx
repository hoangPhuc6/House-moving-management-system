import { useMemo, useState } from 'react';
import { CalendarClock, CalendarRange, CheckCircle2, Crown, Loader2, RefreshCw, Save, Truck, Users } from 'lucide-react';
import { Alert, Badge, Button, Card, EmptyState, Field, Input, KeyValue, PageHeader, Select, Tabs, cx } from '@/components/ui';
import { BOOKING_STATUS, formatDateTime } from '@/features/customer/bookings/status';
import { managementBookingApi, scheduleApi } from '@/features/coordinator/services/coordinatorApi';
import type { AssignStaffItem, FieldStage, ScheduleDetail, StaffAssignmentRole } from '@/features/coordinator/services/types';
import type { BookingStatus, Quotation } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { addHours, fromInput, toInput } from './time';

const STAGE_LABEL: Record<FieldStage, string> = {
  NOT_STARTED: 'Chưa bắt đầu',
  MATERIALS_PICKED: 'Đã nhận vật tư',
  WORKING: 'Đang bốc xếp',
  MOVING: 'Đang chở',
  ARRIVED: 'Đã tới nơi',
  HANDED_OVER: 'Đã bàn giao',
};

const EDITABLE: BookingStatus[] = ['QUOTED_PENDING_SCHEDULE', 'ASSIGNED'];

const inputCls =
  'w-full rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none';

/** Báo giá đang hiệu lực (bản ACCEPTED mới nhất): số giờ, số người, xe cần. */
const useEffectiveQuote = (bookingId: number) => {
  const q = useApiQuery((s) => managementBookingApi.quotations(bookingId, s), [bookingId]);
  const effective: Quotation | null = q.data?.find((x) => x.status === 'ACCEPTED') ?? null;
  return { query: q, effective };
};

const CreateSchedule = ({ bookingId, desiredStartAt, hours, onCreated }: { bookingId: number; desiredStartAt: string; hours: number; onCreated: () => void }) => {
  const { dispatch } = useApp();
  const [start, setStart] = useState(toInput(desiredStartAt));
  const [end, setEnd] = useState(toInput(addHours(desiredStartAt, hours)));
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      await scheduleApi.create(bookingId, { scheduledStartAt: fromInput(start), scheduledEndAt: fromInput(end), note: note.trim() || undefined });
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã lập chuyến, tiếp tục xếp xe và người' });
      onCreated();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-3">
      <Alert tone="info" title="Đơn chưa có chuyến">Lập chuyến theo giờ khách muốn và số giờ trong báo giá ({String(hours).replace('.', ',')} giờ), chỉnh nếu đã thống nhất giờ khác.</Alert>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Bắt đầu *">
          <input type="datetime-local" value={start} onChange={(e) => setStart(e.target.value)} className={inputCls} />
        </Field>
        <Field label="Kết thúc dự kiến *">
          <input type="datetime-local" value={end} onChange={(e) => setEnd(e.target.value)} className={inputCls} />
        </Field>
      </div>
      <Field label="Ghi chú">
        <Input value={note} onChange={(e) => setNote(e.target.value)} maxLength={5000} />
      </Field>
      {error && <Alert tone="danger" title={error} />}
      <div className="flex justify-end">
        <Button icon={CalendarClock} onClick={() => void submit()} disabled={saving || !start || !end}>
          {saving ? 'Đang lập…' : 'Lập chuyến'}
        </Button>
      </div>
    </div>
  );
};

const VehiclePicker = ({ detail, editable, onSaved }: { detail: ScheduleDetail; editable: boolean; onSaved: (d: ScheduleDetail) => void }) => {
  const { dispatch } = useApp();
  const s = detail.schedule;
  const assigned = s.vehicles.filter((v) => v.status === 'ASSIGNED');
  const avail = useApiQuery((sig) => scheduleApi.availableVehicles(s.scheduledStartAt, s.scheduledEndAt, sig), [s.scheduledStartAt, s.scheduledEndAt], editable);
  const [picked, setPicked] = useState<number[]>(assigned.map((v) => v.vehicleId));
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const options = useMemo(() => {
    const map = new Map<number, { id: number; plate: string; typeId: number; typeName: string; tons: number }>();
    assigned.forEach((v) => map.set(v.vehicleId, { id: v.vehicleId, plate: v.licensePlate, typeId: v.vehicleTypeId, typeName: v.vehicleTypeName, tons: v.capacityTons }));
    avail.data?.forEach((v) => map.set(v.id, { id: v.id, plate: v.licensePlate, typeId: v.vehicleTypeId, typeName: v.vehicleTypeName, tons: v.capacityTons }));
    return [...map.values()].sort((a, b) => a.typeName.localeCompare(b.typeName) || a.plate.localeCompare(b.plate));
  }, [assigned, avail.data]);

  const save = async () => {
    setSaving(true);
    setError(null);
    try {
      onSaved(await scheduleApi.assignVehicles(s.id, picked));
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã lưu xe của chuyến' });
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-3">
      <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
        <Truck className="size-4 text-brand" /> Xe
      </p>
      <ul className="flex flex-wrap gap-1.5">
        {detail.team.vehicles.map((v) => (
          <li key={v.vehicleTypeId}>
            <Badge tone={v.assigned >= v.required ? 'success' : 'warning'}>
              {v.vehicleTypeName}: {v.assigned}/{v.required}
            </Badge>
          </li>
        ))}
      </ul>
      {!editable ? (
        <ul className="space-y-1 text-sm">
          {assigned.map((v) => (
            <li key={v.vehicleId}>
              {v.licensePlate} • {v.vehicleTypeName}
            </li>
          ))}
        </ul>
      ) : avail.error ? (
        <Alert tone="danger" title="Không tải được xe rảnh">{errorMessage(avail.error)}</Alert>
      ) : !avail.data ? (
        <p className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải xe rảnh…
        </p>
      ) : options.length === 0 ? (
        <Alert tone="warning" title="Không còn xe nào rảnh trong khung giờ này" />
      ) : (
        <>
          <ul className="grid gap-2 sm:grid-cols-2">
            {options.map((v) => {
              const on = picked.includes(v.id);
              return (
                <li key={v.id}>
                  <label className={cx('flex cursor-pointer items-center gap-3 rounded-xl border px-3 py-2 text-sm', on ? 'border-brand bg-brand/5' : 'border-slate-200')}>
                    <input type="checkbox" checked={on} onChange={() => setPicked((p) => (on ? p.filter((x) => x !== v.id) : [...p, v.id]))} />
                    <span className="min-w-0">
                      <span className="block font-semibold text-slate-900">{v.plate}</span>
                      <span className="block text-xs text-slate-500">
                        {v.typeName} • {String(v.tons).replace('.', ',')} tấn
                      </span>
                    </span>
                  </label>
                </li>
              );
            })}
          </ul>
          {error && <Alert tone="danger" title={error} />}
          <div className="flex justify-end">
            <Button size="sm" icon={Save} onClick={() => void save()} disabled={saving || picked.length === 0}>
              {saving ? 'Đang lưu…' : 'Lưu xe'}
            </Button>
          </div>
        </>
      )}
    </div>
  );
};

interface StaffRow {
  userId: number;
  name: string;
  code: string;
  license: string | null;
  available: boolean;
  busyReason: string | null;
  on: boolean;
  role: StaffAssignmentRole;
  vehicleId: number | null;
}

const StaffPicker = ({ detail, editable, onSaved }: { detail: ScheduleDetail; editable: boolean; onSaved: (d: ScheduleDetail) => void }) => {
  const { dispatch } = useApp();
  const s = detail.schedule;
  const assigned = s.staff.filter((x) => x.status === 'ASSIGNED');
  const vehicles = s.vehicles.filter((v) => v.status === 'ASSIGNED');
  const avail = useApiQuery((sig) => scheduleApi.availableStaff(s.scheduledStartAt, s.scheduledEndAt, sig), [s.scheduledStartAt, s.scheduledEndAt], editable);
  const [edits, setEdits] = useState<Record<number, Partial<StaffRow>>>({});
  const [leader, setLeader] = useState<number | null>(assigned.find((x) => x.leader)?.userId ?? null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const rows: StaffRow[] = useMemo(() => {
    const base = new Map<number, StaffRow>();
    avail.data?.forEach((x) =>
      base.set(x.userId, { userId: x.userId, name: x.fullName, code: x.staffCode, license: x.licenseClass ?? null, available: x.available, busyReason: x.busyReason ?? null, on: false, role: 'LOADER', vehicleId: null }),
    );
    assigned.forEach((a) => {
      const prev = base.get(a.userId);
      base.set(a.userId, {
        userId: a.userId,
        name: a.fullName,
        code: a.staffCode,
        license: prev?.license ?? null,
        available: true,
        busyReason: null,
        on: true,
        role: a.role,
        vehicleId: a.vehicleId,
      });
    });
    return [...base.values()].map((r) => ({ ...r, ...edits[r.userId] }));
  }, [avail.data, assigned, edits]);

  const set = (userId: number, patch: Partial<StaffRow>) => setEdits((e) => ({ ...e, [userId]: { ...e[userId], ...patch } }));
  const chosen = rows.filter((r) => r.on);

  const save = async () => {
    const items: AssignStaffItem[] = chosen.map((r) => ({
      userId: r.userId,
      role: r.role,
      vehicleId: r.role === 'DRIVER' ? r.vehicleId : null,
      leader: r.userId === leader,
    }));
    if (items.some((i) => i.role === 'DRIVER' && i.vehicleId == null)) {
      setError('Chọn xe cho từng tài xế');
      return;
    }
    if (leader == null || !chosen.some((r) => r.userId === leader)) {
      setError('Chọn một trưởng nhóm (Leader) trong số người đã xếp');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      onSaved(await scheduleApi.assignStaff(s.id, items));
      setEdits({});
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã lưu người của chuyến' });
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-3">
      <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
        <Users className="size-4 text-brand" /> Người
        <Badge tone={detail.team.assignedWorkers >= detail.team.requiredWorkers ? 'success' : 'warning'}>
          {detail.team.assignedWorkers}/{detail.team.requiredWorkers} người (gồm tài xế)
        </Badge>
      </p>
      {!editable ? (
        <ul className="space-y-1 text-sm">
          {assigned.map((a) => (
            <li key={a.assignmentId} className="flex items-center gap-2">
              {a.leader && <Crown className="size-3.5 text-amber-500" />}
              {a.fullName} • {a.role === 'DRIVER' ? `Tài xế ${a.licensePlate ?? ''}` : 'Bốc xếp'}
            </li>
          ))}
        </ul>
      ) : avail.error ? (
        <Alert tone="danger" title="Không tải được nhân viên">{errorMessage(avail.error)}</Alert>
      ) : !avail.data ? (
        <p className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải nhân viên…
        </p>
      ) : (
        <>
          {vehicles.length === 0 && <Alert tone="info" title="Xếp xe trước để chọn tài xế" />}
          <div className="overflow-x-auto rounded-xl border border-slate-200">
            <table className="w-full min-w-[560px] text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold text-slate-500">
                <tr>
                  <th className="px-3 py-2">Nhân viên</th>
                  <th className="px-3 py-2">Vai trò</th>
                  <th className="px-3 py-2">Xe lái</th>
                  <th className="px-3 py-2 text-center">Leader</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {rows.map((r) => (
                  <tr key={r.userId} className={cx(!r.available && !r.on && 'opacity-50')}>
                    <td className="px-3 py-2">
                      <label className="flex items-center gap-2">
                        <input type="checkbox" checked={r.on} disabled={!r.available && !r.on} onChange={() => set(r.userId, { on: !r.on })} />
                        <span>
                          <span className="block font-medium text-slate-900">{r.name}</span>
                          <span className="block text-xs text-slate-500">
                            {r.code}
                            {r.license && <> • bằng {r.license}</>}
                            {!r.available && !r.on && <> • bận{r.busyReason ? `: ${r.busyReason}` : ''}</>}
                          </span>
                        </span>
                      </label>
                    </td>
                    <td className="px-3 py-2">
                      <Select value={r.role} disabled={!r.on} onChange={(e) => set(r.userId, { role: e.target.value as StaffAssignmentRole })} className="h-9">
                        <option value="LOADER">Bốc xếp</option>
                        <option value="DRIVER" disabled={!r.license}>
                          Tài xế{!r.license ? ' (không có bằng)' : ''}
                        </option>
                      </Select>
                    </td>
                    <td className="px-3 py-2">
                      {r.on && r.role === 'DRIVER' ? (
                        <Select value={r.vehicleId ?? ''} onChange={(e) => set(r.userId, { vehicleId: e.target.value ? Number(e.target.value) : null })} className="h-9">
                          <option value="">— Chọn xe —</option>
                          {vehicles.map((v) => (
                            <option key={v.vehicleId} value={v.vehicleId}>
                              {v.licensePlate}
                            </option>
                          ))}
                        </Select>
                      ) : (
                        <span className="text-xs text-slate-400">—</span>
                      )}
                    </td>
                    <td className="px-3 py-2 text-center">
                      <input type="radio" name={`leader-${s.id}`} checked={leader === r.userId} disabled={!r.on} onChange={() => setLeader(r.userId)} aria-label={`Chọn ${r.name} làm Leader`} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {error && <Alert tone="danger" title={error} />}
          <div className="flex justify-end">
            <Button size="sm" icon={Save} onClick={() => void save()} disabled={saving || chosen.length === 0}>
              {saving ? 'Đang lưu…' : 'Lưu người'}
            </Button>
          </div>
        </>
      )}
    </div>
  );
};

const Reschedule = ({ detail, onSaved }: { detail: ScheduleDetail; onSaved: (d: ScheduleDetail) => void }) => {
  const { dispatch } = useApp();
  const s = detail.schedule;
  const [open, setOpen] = useState(false);
  const [start, setStart] = useState(toInput(s.scheduledStartAt));
  const [end, setEnd] = useState(toInput(s.scheduledEndAt));
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) {
    return (
      <Button size="sm" variant="ghost" icon={CalendarClock} onClick={() => setOpen(true)}>
        Đổi giờ chuyến
      </Button>
    );
  }
  const submit = async () => {
    if (!reason.trim()) {
      setError('Nhập lý do đổi giờ');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      onSaved(await scheduleApi.reschedule(s.id, { scheduledStartAt: fromInput(start), scheduledEndAt: fromInput(end), reason: reason.trim() }));
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã đổi giờ chuyến' });
      setOpen(false);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };
  return (
    <div className="w-full space-y-3 rounded-xl border border-slate-200 p-3">
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Bắt đầu mới">
          <input type="datetime-local" value={start} onChange={(e) => setStart(e.target.value)} className={inputCls} />
        </Field>
        <Field label="Kết thúc mới">
          <input type="datetime-local" value={end} onChange={(e) => setEnd(e.target.value)} className={inputCls} />
        </Field>
      </div>
      <Field label="Lý do *">
        <Input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={1000} placeholder="VD: Khách xin lùi 1 tiếng" />
      </Field>
      {error && <Alert tone="danger" title={error} />}
      <div className="flex justify-end gap-2">
        <Button size="sm" variant="secondary" onClick={() => setOpen(false)}>
          Hủy
        </Button>
        <Button size="sm" onClick={() => void submit()} disabled={saving}>
          {saving ? 'Đang lưu…' : 'Đổi giờ'}
        </Button>
      </div>
    </div>
  );
};

export const SchedulePanel = ({ bookingId, onChanged }: { bookingId: number; onChanged: () => void }) => {
  const booking = useApiQuery((s) => managementBookingApi.get(bookingId, s), [bookingId]);
  const schedule = useApiQuery((s) => scheduleApi.ofBooking(bookingId, s), [bookingId]);
  const { query: quotes, effective } = useEffectiveQuote(bookingId);
  const [override, setOverride] = useState<ScheduleDetail | null>(null);
  const detail = override ?? schedule.data;

  const saved = (d: ScheduleDetail) => {
    setOverride(d);
    if (d.bookingStatus !== booking.data?.status) {
      booking.reload();
      onChanged();
    }
  };

  const error = booking.error ?? schedule.error ?? quotes.error;
  if (error) return <Alert tone="danger" title="Không tải được chuyến">{errorMessage(error)}</Alert>;
  if (!booking.data || schedule.loading || !quotes.data) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải…
      </p>
    );
  }
  const b = booking.data;
  const status = detail?.bookingStatus ?? b.status;
  const editable = detail != null && EDITABLE.includes(status) && detail.schedule.fieldStage === 'NOT_STARTED';

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <p className="text-lg font-bold text-slate-900">{b.bookingCode}</p>
          <p className="text-xs text-slate-500">
            {b.serviceMode === 'TRUCK_ONLY' ? 'Thuê xe' : 'Trọn gói'} • {b.contactName} • {b.contactPhone}
          </p>
        </div>
        <Badge tone={BOOKING_STATUS[status].tone}>{BOOKING_STATUS[status].label}</Badge>
      </div>
      <div className="space-y-1 text-sm">
        <KeyValue label="Khách muốn bắt đầu" value={formatDateTime(b.desiredStartAt)} />
        {b.route && <KeyValue label="Lộ trình" value={<span className="text-right">{b.route.pickupAddress} → {b.route.dropoffAddress}</span>} />}
        {effective && (
          <KeyValue
            label={`Báo giá phiên bản ${effective.version}`}
            value={`${effective.basis?.workers ?? '—'} người • ${String(effective.estimatedHours ?? '—').replace('.', ',')} giờ`}
          />
        )}
      </div>

      {!detail ? (
        effective ? (
          <CreateSchedule bookingId={b.id} desiredStartAt={b.desiredStartAt} hours={Number(effective.estimatedHours ?? 2)} onCreated={schedule.reload} />
        ) : (
          <Alert tone="warning" title="Đơn chưa có báo giá đã chấp nhận" />
        )
      ) : (
        <>
          <div className="flex flex-wrap items-center gap-2 rounded-xl bg-slate-50 px-3 py-2 text-sm">
            <CalendarRange className="size-4 text-slate-500" />
            <span className="font-semibold text-slate-900">
              {formatDateTime(detail.schedule.scheduledStartAt)} → {formatDateTime(detail.schedule.scheduledEndAt)}
            </span>
            <Badge tone="info">{STAGE_LABEL[detail.schedule.fieldStage]}</Badge>
            {editable && <Reschedule key={detail.schedule.updatedAt} detail={detail} onSaved={saved} />}
          </div>
          {detail.team.complete ? (
            <Alert tone="success" icon={CheckCircle2} title="Đã xếp đủ xe và người" />
          ) : (
            <Alert tone="warning" title="Chưa đủ xe / người theo báo giá">
              <ul className="list-disc pl-4">
                {detail.team.missing.map((m) => (
                  <li key={m}>{m}</li>
                ))}
              </ul>
            </Alert>
          )}
          {!editable && <p className="text-xs text-slate-500">Đội đã bắt đầu hoặc đơn đã qua bước xếp lịch nên không sửa được.</p>}
          <VehiclePicker key={`v-${detail.schedule.updatedAt}`} detail={detail} editable={editable} onSaved={saved} />
          <StaffPicker key={`s-${detail.schedule.updatedAt}`} detail={detail} editable={editable} onSaved={saved} />
        </>
      )}
    </div>
  );
};

type ListView = 'QUOTED_PENDING_SCHEDULE' | 'ASSIGNED';

/** Điều phối lập chuyến, xếp xe và người cho đơn đã cọc (F-08, T-03). */
export const ScheduleModule = () => {
  const [view, setView] = useState<ListView>('QUOTED_PENDING_SCHEDULE');
  const list = useApiQuery((s) => managementBookingApi.list({ status: view, size: 50 }, s), [view]);
  const [selected, setSelected] = useState<number | null>(null);
  const items = list.data?.items ?? [];
  const current = items.some((b) => b.id === selected) ? selected : (items[0]?.id ?? null);

  return (
    <>
      <PageHeader
        eyebrow="Điều phối"
        title="Xếp xe & người"
        subtitle="Đơn đã cọc cần lập chuyến và xếp đủ xe, người theo báo giá. Xếp đủ thì đơn chuyển sang Đã xếp xe."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={list.reload} disabled={list.loading}>
            Làm mới
          </Button>
        }
      />
      <Tabs<ListView>
        className="mb-4"
        value={view}
        onChange={(v) => {
          setView(v);
          setSelected(null);
        }}
        tabs={[
          { id: 'QUOTED_PENDING_SCHEDULE', label: 'Chờ xếp' },
          { id: 'ASSIGNED', label: 'Đã xếp' },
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
          <EmptyState icon={CalendarRange} title={view === 'ASSIGNED' ? 'Chưa có đơn nào đã xếp' : 'Không có đơn chờ xếp'} />
        </Card>
      ) : (
        <div className="grid gap-4 lg:grid-cols-[320px_1fr] lg:items-start">
          <Card padded={false}>
            <ul className="divide-y divide-slate-100">
              {items.map((b) => (
                <li key={b.id}>
                  <button type="button" onClick={() => setSelected(b.id)} className={cx('w-full px-4 py-3 text-left text-sm hover:bg-slate-50', current === b.id && 'bg-brand/5')}>
                    <p className="flex items-center gap-2 font-semibold text-slate-900">
                      {b.bookingCode}
                      <Badge tone="neutral">{b.serviceMode === 'TRUCK_ONLY' ? 'Thuê xe' : 'Trọn gói'}</Badge>
                    </p>
                    <p className="text-xs text-slate-500">{formatDateTime(b.desiredStartAt)}</p>
                    <p className="truncate text-xs text-slate-500">{b.pickupAddress}</p>
                  </button>
                </li>
              ))}
            </ul>
          </Card>
          <Card>{current != null && <SchedulePanel key={current} bookingId={current} onChanged={list.reload} />}</Card>
        </div>
      )}
    </>
  );
};
