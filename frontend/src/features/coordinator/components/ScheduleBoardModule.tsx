import { type ReactNode, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AlertTriangle, CalendarOff, CalendarRange, ChevronLeft, ChevronRight, Loader2, RefreshCw, Truck, Users } from 'lucide-react';
import { Alert, Badge, Button, Card, CardHeader, cx, Input, PageHeader } from '@/components/ui';
import { dateRangeText, DOWNTIME_REASON, DowntimeModal, type DowntimeSubject } from '@/features/coordinator/components/DowntimeModal';
import { managementBookingApi, managementSurveyApi, scheduleApi, downtimeApi } from '@/features/coordinator/services/coordinatorApi';
import type { ResourceDowntime, ScheduleDetail } from '@/features/coordinator/services/types';
import { formatDateTime, SURVEY_METHOD_LABEL } from '@/features/customer/bookings/status';
import { useApiQuery } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';

/** Trục giờ của bảng: 06:00 → 24:00. */
const START_H = 6;
const END_H = 24;
const SPAN = END_H - START_H;
const HOUR_MARKS = Array.from({ length: SPAN / 2 + 1 }, (_, i) => START_H + i * 2);

const localDate = (d: Date) => d.toLocaleDateString('sv-SE');
const addDays = (day: string, n: number) => {
  const d = new Date(`${day}T00:00:00`);
  d.setDate(d.getDate() + n);
  return localDate(d);
};
const WEEKDAY = ['Chủ nhật', 'Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy'];
const dayTitle = (day: string, today: string) => {
  const d = new Date(`${day}T00:00:00`);
  const prefix = day === today ? 'Hôm nay' : day === addDays(today, 1) ? 'Ngày mai' : WEEKDAY[d.getDay()];
  return `${prefix}, ${day.split('-').reverse().join('/')}`;
};

/** Giờ trong ngày `day` của một mốc ISO (cắt về trục 06–24 khi chuyến kéo qua ngày khác). */
const hourOf = (iso: string, day: string): number => {
  if (iso.slice(0, 10) < day) return START_H;
  if (iso.slice(0, 10) > day) return END_H;
  return Number(iso.slice(11, 13)) + Number(iso.slice(14, 16)) / 60;
};

interface Block {
  key: string;
  bookingId: number;
  label: string;
  title: string;
  from: number;
  to: number;
  kind: 'move' | 'survey';
}

interface Row {
  key: string;
  subject: DowntimeSubject;
  sub: string;
  blocks: Block[];
  off: ResourceDowntime | null;
}

const overlaps = (blocks: Block[]) => blocks.some((a, i) => blocks.some((b, j) => i < j && a.from < b.to && b.from < a.to));

const HourAxis = () => (
  <div className="grid grid-cols-[170px_1fr] border-b border-slate-100 pb-1 text-[11px] font-semibold text-slate-400 tabular-nums">
    <span />
    <div className="relative h-4">
      {HOUR_MARKS.map((h) => (
        <span key={h} className="absolute -translate-x-1/2" style={{ left: `${((h - START_H) / SPAN) * 100}%` }}>
          {String(h).padStart(2, '0')}:00
        </span>
      ))}
    </div>
  </div>
);

const Timeline = ({ blocks, off, onOpen }: { blocks: Block[]; off: ResourceDowntime | null; onOpen: (b: Block) => void }) => {
  const clash = overlaps(blocks);
  return (
    <div
      className={cx('relative h-9 rounded-lg bg-slate-50', off && 'bg-[repeating-linear-gradient(45deg,#fef3c7_0,#fef3c7_6px,#fffbeb_6px,#fffbeb_12px)]')}
      title={off ? `${DOWNTIME_REASON[off.reason].label} ${dateRangeText(off)}` : undefined}
    >
      {HOUR_MARKS.slice(1, -1).map((h) => (
        <span key={h} className="absolute inset-y-0 w-px bg-slate-200/70" style={{ left: `${((h - START_H) / SPAN) * 100}%` }} />
      ))}
      {off && blocks.length === 0 && <span className="absolute inset-0 grid place-items-center text-[11px] font-semibold text-amber-700">{DOWNTIME_REASON[off.reason].label}</span>}
      {blocks.map((b) => {
        const left = ((Math.max(b.from, START_H) - START_H) / SPAN) * 100;
        const width = Math.max(((Math.min(b.to, END_H) - Math.max(b.from, START_H)) / SPAN) * 100, 2);
        return (
          <button
            key={b.key}
            type="button"
            title={b.title}
            onClick={() => onOpen(b)}
            className={cx(
              'absolute inset-y-1 truncate rounded-md px-2 text-left text-[11px] font-semibold text-white',
              b.kind === 'move' ? 'bg-slate-800 hover:bg-slate-700' : 'bg-blue-600 hover:bg-blue-500',
              (clash || off) && 'ring-2 ring-rose-500',
            )}
            style={{ left: `${left}%`, width: `${width}%` }}
          >
            {b.label}
          </button>
        );
      })}
    </div>
  );
};

const Board = ({ rows, onOpen, onLabel }: { rows: Row[]; onOpen: (b: Block) => void; onLabel: (r: Row) => void }) => (
  <div className="overflow-x-auto px-5 pb-5">
    <div className="min-w-[760px]">
      <HourAxis />
      {rows.map((r) => (
        <div key={r.key} className="grid grid-cols-[170px_1fr] items-center border-b border-slate-50 py-1.5">
          <button type="button" onClick={() => onLabel(r)} className="min-w-0 pr-3 text-left" title="Ghi lịch nghỉ">
            <span className="block truncate text-sm font-semibold text-slate-900 hover:underline">{r.subject.name}</span>
            <span className="block truncate text-xs text-slate-500">{r.off ? <span className="font-semibold text-amber-700">{DOWNTIME_REASON[r.off.reason].label}</span> : r.sub}</span>
          </button>
          <Timeline blocks={r.blocks} off={r.off} onOpen={onOpen} />
        </div>
      ))}
      {rows.length === 0 && <p className="py-6 text-center text-sm text-slate-400">Không có dữ liệu.</p>}
    </div>
  </div>
);

/** Tải mọi thứ của một ngày: chuyến (kèm đội), khảo sát đã phân, xe / người rảnh, lịch nghỉ, đơn đã cọc chưa xếp. */
const useDay = (day: string) => {
  const start = `${day}T00:00:00`;
  const end = `${day}T23:59:00`;
  const schedules = useApiQuery(
    async (s) => {
      const page = await scheduleApi.list({ from: day, to: day }, s);
      const active = page.items.filter((x) => x.bookingStatus !== 'CANCELLED' && x.bookingStatus !== 'EXPIRED');
      return Promise.all(active.map((x) => scheduleApi.get(x.id, s)));
    },
    [day],
  );
  const surveys = useApiQuery((s) => managementSurveyApi.list({ status: 'ASSIGNED', size: 100 }, s), []);
  const vehicles = useApiQuery((s) => scheduleApi.availableVehicles(start, end, s), [day]);
  const staff = useApiQuery((s) => scheduleApi.availableStaff(start, end, s), [day]);
  const downtimes = useApiQuery((s) => downtimeApi.list({ from: day, to: addDays(day, 30) }, s), [day]);
  const unscheduled = useApiQuery((s) => managementBookingApi.list({ status: 'QUOTED_PENDING_SCHEDULE', startFrom: start, startTo: end, size: 50 }, s), [day]);
  const all = [schedules, surveys, vehicles, staff, downtimes, unscheduled];
  return {
    schedules,
    surveys,
    vehicles,
    staff,
    downtimes,
    unscheduled,
    loading: all.some((q) => !q.data && !q.error),
    error: all.find((q) => q.error)?.error ?? null,
    reload: () => all.forEach((q) => q.reload()),
  };
};

/**
 * Lịch xe & nhân sự của một ngày: mỗi xe / người một dòng trên trục giờ 06–24, khối đen là chuyến, khối xanh là khảo sát,
 * nền vàng là lịch nghỉ, viền đỏ là trùng lịch. Bấm khối để mở đơn, bấm tên để ghi lịch nghỉ.
 */
export const ScheduleBoardModule = () => {
  const navigate = useNavigate();
  const today = localDate(new Date());
  const [day, setDay] = useState(today);
  const [subject, setSubject] = useState<{ s: DowntimeSubject; existing: ResourceDowntime | null } | null>(null);
  const d = useDay(day);

  const details: ScheduleDetail[] = d.schedules.data ?? [];
  const downs = d.downtimes.data?.items ?? [];
  const offOn = (target: 'VEHICLE' | 'STAFF', id: number) =>
    downs.find((x) => x.target === target && (target === 'VEHICLE' ? x.vehicleId === id : x.staffUserId === id) && x.fromDate <= day && day <= x.toDate) ?? null;

  const moveBlock = (x: ScheduleDetail, extra: string): Block => ({
    key: `m${x.schedule.id}-${extra}`,
    bookingId: x.bookingId,
    label: x.bookingCode,
    title: `${x.bookingCode} · ${formatDateTime(x.schedule.scheduledStartAt)} → ${formatDateTime(x.schedule.scheduledEndAt)}`,
    from: hourOf(x.schedule.scheduledStartAt, day),
    to: hourOf(x.schedule.scheduledEndAt, day),
    kind: 'move',
  });

  // Xe: rảnh cả ngày ∪ có chuyến ∪ đang nghỉ (backend không có danh sách xe cho Điều phối).
  const vehicleMap = new Map<number, { name: string; sub: string }>();
  for (const v of d.vehicles.data ?? []) vehicleMap.set(v.id, { name: v.licensePlate, sub: v.vehicleTypeName });
  for (const x of details) for (const v of x.schedule.vehicles) if (v.status === 'ASSIGNED') vehicleMap.set(v.vehicleId, { name: v.licensePlate, sub: v.vehicleTypeName });
  for (const x of downs) if (x.target === 'VEHICLE' && x.vehicleId != null && !vehicleMap.has(x.vehicleId)) vehicleMap.set(x.vehicleId, { name: x.licensePlate ?? `Xe #${x.vehicleId}`, sub: '' });
  const vehicleRows: Row[] = [...vehicleMap.entries()]
    .map(([id, v]) => ({
      key: `v${id}`,
      subject: { target: 'VEHICLE' as const, id, name: v.name },
      sub: v.sub,
      blocks: details.filter((x) => x.schedule.vehicles.some((a) => a.vehicleId === id && a.status === 'ASSIGNED')).map((x) => moveBlock(x, `v${id}`)),
      off: offOn('VEHICLE', id),
    }))
    .sort((a, b) => a.subject.name.localeCompare(b.subject.name));

  // Người: rảnh ∪ có chuyến ∪ có khảo sát hôm đó ∪ đang nghỉ.
  const daySurveys = (d.surveys.data?.items ?? []).filter((s) => s.surveyDate === day && s.staff && s.timeSlot);
  const staffMap = new Map<number, { name: string; sub: string }>();
  for (const p of d.staff.data ?? []) staffMap.set(p.userId, { name: p.fullName, sub: p.licenseClass ? `Bằng ${p.licenseClass}` : 'Bốc xếp' });
  for (const x of details) for (const p of x.schedule.staff) if (p.status === 'ASSIGNED' && !staffMap.has(p.userId)) staffMap.set(p.userId, { name: p.fullName, sub: p.staffCode });
  for (const s of daySurveys) if (!staffMap.has(s.staff!.userId)) staffMap.set(s.staff!.userId, { name: s.staff!.fullName, sub: s.staff!.staffCode });
  for (const x of downs) if (x.target === 'STAFF' && x.staffUserId != null && !staffMap.has(x.staffUserId)) staffMap.set(x.staffUserId, { name: x.staffName ?? `NV #${x.staffUserId}`, sub: '' });
  const staffRows: Row[] = [...staffMap.entries()]
    .map(([id, p]) => ({
      key: `p${id}`,
      subject: { target: 'STAFF' as const, id, name: p.name },
      sub: p.sub,
      blocks: [
        ...details
          .filter((x) => x.schedule.staff.some((a) => a.userId === id && a.status === 'ASSIGNED'))
          .map((x) => {
            const me = x.schedule.staff.find((a) => a.userId === id && a.status === 'ASSIGNED')!;
            return { ...moveBlock(x, `p${id}`), label: `${x.bookingCode}${me.leader ? ' · Leader' : ''}` };
          }),
        ...daySurveys
          .filter((s) => s.staff!.userId === id)
          .map((s) => ({
            key: `s${s.id}`,
            bookingId: s.bookingId,
            label: `KS ${s.bookingCode}`,
            title: `Khảo sát ${SURVEY_METHOD_LABEL[s.surveyMethod]} ${s.bookingCode} · ${s.timeSlot!.startTime}–${s.timeSlot!.endTime}`,
            from: hourOf(`${day}T${s.timeSlot!.startTime}`, day),
            to: hourOf(`${day}T${s.timeSlot!.endTime}`, day),
            kind: 'survey' as const,
          })),
      ],
      off: offOn('STAFF', id),
    }))
    .sort((a, b) => a.subject.name.localeCompare(b.subject.name));

  const busyVehicles = vehicleRows.filter((r) => r.blocks.length > 0).length;
  const busyStaff = staffRows.filter((r) => r.blocks.length > 0).length;
  const clashes = [...vehicleRows, ...staffRows].filter((r) => overlaps(r.blocks) || (r.off && r.blocks.length > 0)).length;
  const upcoming = downs.filter((x) => x.toDate >= day).sort((a, b) => a.fromDate.localeCompare(b.fromDate));
  const unscheduled = d.unscheduled.data?.items ?? [];
  const openBlock = (b: Block) => navigate(`${ROUTES.coordinator.orderDetail(b.bookingId)}?tab=${b.kind === 'move' ? 'dispatch' : 'quote'}`);
  const nameOf = (x: ResourceDowntime) => (x.target === 'VEHICLE' ? `Xe ${x.licensePlate ?? x.vehicleId}` : (x.staffName ?? `NV #${x.staffUserId}`));

  const stat = (label: string, value: ReactNode, tone = 'text-slate-900') => (
    <Card key={label} className="!py-3">
      <p className={cx('text-2xl font-bold tabular-nums', tone)}>{value}</p>
      <p className="text-xs font-medium text-slate-500">{label}</p>
    </Card>
  );

  return (
    <>
      <PageHeader
        eyebrow="Lịch xe & nhân sự"
        title={dayTitle(day, today)}
        subtitle="Lịch vận chuyển và khảo sát trong ngày. Bấm vào một khối để mở đơn, bấm tên xe / người để ghi lịch nghỉ."
        actions={
          <div className="flex items-center gap-2">
            <Button size="sm" variant="secondary" icon={ChevronLeft} onClick={() => setDay((x) => addDays(x, -1))} aria-label="Ngày trước" />
            <Input type="date" value={day} onChange={(e) => e.target.value && setDay(e.target.value)} className="h-9 w-40 tabular-nums" />
            <Button size="sm" variant="secondary" icon={ChevronRight} onClick={() => setDay((x) => addDays(x, 1))} aria-label="Ngày sau" />
            {day !== today && (
              <Button size="sm" variant="dark" onClick={() => setDay(today)}>
                Hôm nay
              </Button>
            )}
            <Button size="sm" variant="secondary" icon={RefreshCw} onClick={d.reload} aria-label="Làm mới" />
          </div>
        }
      />

      {d.error != null && <Alert tone="danger" className="mb-4" title="Không tải được lịch">{errorMessage(d.error)}</Alert>}
      {d.loading ? (
        <Card className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải lịch…
        </Card>
      ) : (
        <>
          <div className="mb-4 grid grid-cols-2 gap-2 lg:grid-cols-4">
            {stat('Chuyến vận chuyển', details.length)}
            {stat('Xe có lịch', `${busyVehicles}/${vehicleRows.length}`)}
            {stat('Nhân sự có lịch', `${busyStaff}/${staffRows.length}`)}
            {stat('Trùng lịch', clashes, clashes > 0 ? 'text-rose-600' : 'text-emerald-600')}
          </div>

          {upcoming.length > 0 && (
            <Card className="mb-4">
              <CardHeader title={`Lịch nghỉ (${upcoming.length})`} icon={CalendarOff} subtitle="Đang và sắp nghỉ trong 30 ngày, bấm để sửa. Ghi lịch mới bằng cách bấm tên xe / nhân sự bên dưới." />
              <div className="flex flex-wrap gap-2">
                {upcoming.map((x) => (
                  <button
                    key={x.id}
                    type="button"
                    onClick={() => setSubject({ s: { target: x.target, id: (x.target === 'VEHICLE' ? x.vehicleId : x.staffUserId) ?? 0, name: nameOf(x) }, existing: x })}
                    className={cx('flex items-center gap-2 rounded-xl border px-3 py-2 text-left text-sm hover:border-slate-400', x.fromDate <= day && day <= x.toDate ? 'border-amber-300 bg-amber-50/50' : 'border-slate-200')}
                  >
                    <Badge tone={DOWNTIME_REASON[x.reason].tone}>{DOWNTIME_REASON[x.reason].label}</Badge>
                    <span className="font-semibold">{nameOf(x)}</span>
                    <span className="text-slate-500 tabular-nums">{dateRangeText(x)}</span>
                  </button>
                ))}
              </div>
            </Card>
          )}

          {unscheduled.length > 0 && (
            <Card className="mb-4 border-amber-200">
              <CardHeader title={`Đã cọc nhưng chưa xếp xe (${unscheduled.length})`} icon={AlertTriangle} subtitle="Khách muốn đi trong ngày này" />
              <ul className="divide-y divide-slate-100">
                {unscheduled.map((b) => (
                  <li key={b.id} className="flex flex-wrap items-center gap-3 py-2.5">
                    <span className="text-sm font-semibold tabular-nums">{b.bookingCode}</span>
                    <span className="min-w-0 flex-1 truncate text-sm text-slate-600">
                      {b.contactName} · muốn đi {b.desiredStartAt.slice(11, 16)}
                    </span>
                    <Button size="sm" onClick={() => navigate(`${ROUTES.coordinator.orderDetail(b.id)}?tab=dispatch`)}>
                      Xếp xe
                    </Button>
                  </li>
                ))}
              </ul>
            </Card>
          )}

          <Card className="mb-4" padded={false}>
            <div className="p-5 pb-3">
              <CardHeader title="Xe" icon={Truck} subtitle="Bấm biển số để ghi bảo dưỡng / sửa chữa / đăng kiểm" />
            </div>
            <Board rows={vehicleRows} onOpen={openBlock} onLabel={(r) => setSubject({ s: r.subject, existing: r.off })} />
          </Card>

          <Card padded={false}>
            <div className="flex flex-wrap items-center justify-between gap-2 p-5 pb-3">
              <CardHeader title="Nhân sự" icon={Users} subtitle="Chuyến và khảo sát đã phân · Bấm tên để ghi nghỉ phép" />
              <span className="flex flex-wrap items-center gap-3 text-xs text-slate-500">
                <span className="flex items-center gap-1.5">
                  <span className="size-2.5 rounded-sm bg-slate-800" /> Vận chuyển
                </span>
                <span className="flex items-center gap-1.5">
                  <span className="size-2.5 rounded-sm bg-blue-600" /> Khảo sát
                </span>
                <span className="flex items-center gap-1.5">
                  <span className="size-2.5 rounded-sm ring-2 ring-rose-500" /> Trùng lịch
                </span>
              </span>
            </div>
            <Board rows={staffRows} onOpen={openBlock} onLabel={(r) => setSubject({ s: r.subject, existing: r.off })} />
          </Card>

          <p className="mt-3 flex items-center gap-1.5 text-xs text-slate-400">
            <CalendarRange className="size-3.5" /> Chuyến giữ chỗ theo giờ đã lập khi xếp xe; khảo sát theo khung giờ khách hẹn. Xe chỉ hiện khi rảnh, có chuyến hoặc có lịch nghỉ trong ngày.
          </p>
        </>
      )}

      {subject && (
        <DowntimeModal
          key={`${subject.s.target}-${subject.s.id}-${subject.existing?.id ?? 'new'}`}
          subject={subject.s}
          existing={subject.existing}
          defaultFrom={day}
          onClose={() => setSubject(null)}
          onDone={() => {
            setSubject(null);
            d.reload();
          }}
        />
      )}
    </>
  );
};
