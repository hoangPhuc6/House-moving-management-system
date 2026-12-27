import { useState } from 'react';
import { CalendarClock, CalendarRange, CheckCircle2, ChevronDown, ChevronLeft, ChevronRight, Loader2, XCircle } from 'lucide-react';
import { Button, cx } from '@/components/ui';
import { capacityLabel } from '@/constants/pricing';
import { ESTIMATED_JOB_HOURS } from '@/constants/resources';
import { shortDate, weekdayOf } from '@/features/order/surveyStage';
import { Block } from '@/features/staff/components/Block';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { ResourceAvailability } from '@/features/staff/services/types';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { addDaysISO, todayLocalISO } from '@/services/downtime';
import { errorMessage } from '@/services/httpClient';
import { surveyRefOf, vehicleTypeIdOf } from '@/services/store/staffBridge';
import type { Order, SurveyInput } from '@/types';

type Day = ResourceAvailability['days'][number];

/** Lịch hiện 2 tuần, bằng số ngày tối đa API cho xem một lần. */
const DAYS_SHOWN = 14;
/** Luôn thấy ít nhất ngần này ngày trước ngày khách chọn (nếu chưa qua). */
const DAYS_BEFORE = 3;
const MAX_SUGGESTIONS = 3;
const WEEKDAY_HEADS = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'];

const nowTime = () => new Date().toTimeString().slice(0, 5);

const mondayOf = (iso: string) => addDaysISO(iso, -((new Date(`${iso}T00:00:00`).getDay() + 6) % 7));

const dayGap = (a: string, b: string) => Math.abs(new Date(`${a}T00:00:00`).getTime() - new Date(`${b}T00:00:00`).getTime());

const dayLabel = (iso: string) => `${weekdayOf(iso)} ${shortDate(iso)}`;

const typeLabel = (name: string) => name.replace(/^Xe tải\s*/i, '').replace('.', ',');

/**
 * Lịch ngày còn xe và người theo giờ khách muốn đi (đã chừa xe cho đơn đã cọc chưa xếp đội), để người khảo sát thương lượng ngày trước khi gửi báo giá.
 * Mỗi ô so với xe và số người đang đề xuất; bấm một ngày để xem cần bao nhiêu, còn bao nhiêu.
 */
export const ResourceDays = ({ order, proposal, onMove }: { order: Order; proposal: SurveyInput; onMove: (date: string) => void }) => {
  const [open, setOpen] = useState(true);
  const [week, setWeek] = useState(0);
  const [picked, setPicked] = useState<string | null>(null);
  const surveyId = surveyRefOf(order.id)?.surveyId ?? 0;
  const today = todayLocalISO();
  const wanted = order.scheduledDate;
  const thisMonday = mondayOf(today);
  const baseMonday = [mondayOf(addDaysISO(wanted, -DAYS_BEFORE)), thisMonday].sort()[1]!;
  const first = addDaysISO(baseMonday, week * 7);
  const dates = Array.from({ length: DAYS_SHOWN }, (_, i) => addDaysISO(first, i));
  const from = [first, today].sort()[1]!;
  const to = dates[DAYS_SHOWN - 1]!;
  const start = order.timeSlot.slice(0, 5);
  const endMinutes = Number(start.slice(0, 2)) * 60 + Number(start.slice(3, 5)) + Math.round((proposal.estimatedHours > 0 ? proposal.estimatedHours : ESTIMATED_JOB_HOURS) * 60);
  // API nhận một khung giờ trong ngày nên chuyến qua nửa đêm xét tới 23:59
  const end = endMinutes >= 1440 ? '23:59' : `${String(Math.floor(endMinutes / 60)).padStart(2, '0')}:${String(endMinutes % 60).padStart(2, '0')}`;
  // Bấm + / − số giờ liên tục thì chờ dừng tay mới hỏi lại; giờ đi vừa đổi thì hai đầu phải đổi cùng lúc
  const [startTime, endTime] = useDebounced(`${start}|${end}`).split('|') as [string, string];
  const { data, error, loading } = useApiQuery(
    (s) => surveyorApi.resourceAvailability(surveyId, { from, to, startTime, endTime }, s),
    [surveyId, from, to, startTime, endTime],
    surveyId > 0 && open,
  );
  if (surveyId === 0) return null;

  const vehicles = proposal.vehicles.filter((v) => v.qty > 0);
  const people = Math.max(proposal.workers, vehicles.reduce((n, v) => n + v.qty, 0), 1);
  const isPast = (iso: string) => iso < today || (iso === today && start <= nowTime());
  const dayOf = (iso: string) => (isPast(iso) ? undefined : data?.days.find((d) => d.date === iso));

  const vehicleNeeds = (d: Day) =>
    vehicles.map((v) => ({
      typeId: vehicleTypeIdOf(v.capacity),
      label: capacityLabel(v.capacity).replace(/^xe/, 'Xe'),
      need: v.qty,
      have: d.vehicles.find((x) => x.vehicleTypeId === vehicleTypeIdOf(v.capacity))?.available ?? 0,
    }));
  const lackOf = (d: Day) => [...(vehicleNeeds(d).some((n) => n.have < n.need) ? ['xe'] : []), ...(d.availableStaff < people ? ['người'] : [])];

  const selectedDate = picked ?? wanted;
  const selected = dayOf(selectedDate);
  const selectedLack = selected ? lackOf(selected) : [];
  const suggestions =
    selectedLack.length > 0
      ? dates
          .filter((iso) => {
            const d = dayOf(iso);
            return d && lackOf(d).length === 0;
          })
          .sort((a, b) => dayGap(a, selectedDate) - dayGap(b, selectedDate))
          .slice(0, MAX_SUGGESTIONS)
      : [];
  const otherVehicles = selected?.vehicles.filter((v) => !vehicles.some((x) => vehicleTypeIdOf(x.capacity) === v.vehicleTypeId)) ?? [];

  const navCls = 'grid size-8 place-items-center rounded-lg text-slate-500 hover:bg-slate-100 disabled:text-slate-300 disabled:hover:bg-transparent';

  return (
    <Block
      title="Ngày còn xe và người"
      icon={CalendarRange}
      accent
      right={
        <button type="button" onClick={() => setOpen((v) => !v)} aria-expanded={open} aria-label="Ẩn hiện lịch xe và người" className="grid size-8 place-items-center rounded-lg text-slate-400 hover:bg-slate-50">
          <ChevronDown className={cx('size-4 transition-transform', open && 'rotate-180')} />
        </button>
      }
    >
      {open && (
        <>
          <div className="mb-2 flex items-center gap-1">
            <p className="min-w-0 flex-1 text-xs text-slate-500">
              Xét khung <b className="tabular-nums">{start} – {end}</b>, theo xe và số người đang đề xuất.
            </p>
            {loading && <Loader2 className="size-4 animate-spin text-slate-400" aria-label="Đang tải" />}
            <button type="button" onClick={() => setWeek((w) => w - 1)} disabled={first <= thisMonday} aria-label="Tuần trước" className={navCls}>
              <ChevronLeft className="size-4" />
            </button>
            <span className="text-xs font-semibold text-slate-700 tabular-nums">
              {shortDate(first)} – {shortDate(to)}
            </span>
            <button type="button" onClick={() => setWeek((w) => w + 1)} aria-label="Tuần sau" className={navCls}>
              <ChevronRight className="size-4" />
            </button>
          </div>
          {error != null && <p className="mb-2 text-sm text-rose-600">{errorMessage(error)}</p>}

          <div className="grid grid-cols-7 gap-1 sm:gap-1.5">
            {WEEKDAY_HEADS.map((w) => (
              <span key={w} className="pb-0.5 text-center text-[11px] font-semibold text-slate-400">
                {w}
              </span>
            ))}
            {dates.map((iso) => {
              const d = dayOf(iso);
              const lack = d ? lackOf(d) : [];
              const ok = d && lack.length === 0;
              const isWanted = iso === wanted;
              const status = ok ? 'Đủ' : d ? `Thiếu ${lack.join(', ')}` : '';
              return (
                <button
                  key={iso}
                  type="button"
                  disabled={!d}
                  onClick={() => setPicked(iso)}
                  aria-pressed={!!d && iso === selectedDate}
                  aria-label={[dayLabel(iso), isWanted && 'khách chọn', status].filter(Boolean).join(', ')}
                  className={cx(
                    'flex h-14 flex-col items-center justify-center gap-0.5 rounded-lg text-[11px] font-semibold ring-1 transition-colors ring-inset sm:h-16',
                    !d && 'bg-slate-50 text-slate-300 ring-transparent',
                    d && (ok ? 'bg-emerald-50 text-emerald-700 hover:bg-emerald-100' : 'bg-rose-50 text-rose-700 hover:bg-rose-100'),
                    d && (iso === selectedDate ? 'ring-2 ring-slate-800' : ok ? 'ring-emerald-200' : 'ring-rose-200'),
                  )}
                >
                  <span className={cx('grid h-6 min-w-6 place-items-center rounded-full px-1 text-sm tabular-nums', isWanted ? 'bg-brand text-white' : d && 'text-slate-900')}>
                    {iso.endsWith('-01') ? `1/${Number(iso.slice(5, 7))}` : Number(iso.slice(8))}
                  </span>
                  {d && (
                    <>
                      <span className="sm:hidden">{ok ? 'Đủ' : 'Thiếu'}</span>
                      <span className="hidden sm:inline">{status}</span>
                    </>
                  )}
                </button>
              );
            })}
          </div>

          <p className="mt-2 flex items-center gap-1.5 text-xs text-slate-500">
            <span className="size-2.5 rounded-full bg-brand" /> Ngày khách chọn ({shortDate(wanted)}). Bấm một ngày để xem chi tiết.
          </p>

          {selected && (
            <div className="mt-3 rounded-xl bg-slate-50 p-3 text-sm" aria-live="polite">
              <p className="flex flex-wrap items-center justify-between gap-x-3 font-semibold text-slate-900">
                <span>
                  {dayLabel(selected.date)}
                  {selected.date === wanted && <span className="ml-1.5 text-xs text-brand">Khách chọn</span>}
                </span>
                <span className={cx('text-xs', selectedLack.length > 0 ? 'text-rose-600' : 'text-emerald-700')}>{selectedLack.length > 0 ? `Thiếu ${selectedLack.join(', ')}` : 'Đủ xe và người'}</span>
              </p>
              <ul className="mt-1.5 space-y-1">
                {[...vehicleNeeds(selected).map((n) => ({ ...n, total: null })), { typeId: 0, label: 'Người', need: people, have: selected.availableStaff, total: selected.totalStaff }].map((n) => {
                  const enough = n.have >= n.need;
                  return (
                    <li key={n.label} className="flex items-center gap-2 text-slate-700 tabular-nums">
                      {enough ? <CheckCircle2 className="size-4 shrink-0 text-emerald-600" /> : <XCircle className="size-4 shrink-0 text-rose-600" />}
                      <span className="min-w-0 flex-1">{n.label}</span>
                      <span className="text-slate-500">cần {n.need}</span>
                      <span className={cx('w-20 text-right font-semibold', enough ? 'text-slate-900' : 'text-rose-600')}>
                        rảnh {n.have}
                        {n.total !== null && `/${n.total}`}
                      </span>
                    </li>
                  );
                })}
              </ul>
              {otherVehicles.length > 0 && (
                <p className="mt-2 text-xs text-slate-500 tabular-nums">Xe khác còn rảnh: {otherVehicles.map((v) => `${typeLabel(v.vehicleTypeName)} (${v.available})`).join(', ')}</p>
              )}
              {suggestions.length > 0 && (
                <div className="mt-2 flex flex-wrap items-center gap-1.5 text-xs text-slate-600">
                  Ngày gần nhất còn đủ:
                  {suggestions.map((iso) => (
                    <button key={iso} type="button" onClick={() => setPicked(iso)} className="h-7 rounded-full bg-white px-2.5 font-semibold text-emerald-700 ring-1 ring-emerald-200 tabular-nums hover:bg-emerald-50">
                      {dayLabel(iso)}
                    </button>
                  ))}
                </div>
              )}
              {selected.date !== wanted && selectedLack.length === 0 && (
                <Button size="sm" variant="secondary" icon={CalendarClock} className="mt-3" onClick={() => onMove(selected.date)}>
                  Khách đồng ý, đổi sang {dayLabel(selected.date)}
                </Button>
              )}
            </div>
          )}
        </>
      )}
    </Block>
  );
};
