import { type ReactNode, useMemo, useState } from 'react';
import { ArrowDown, Bookmark, CalendarDays, CheckCircle2, CircleDot, Home, Loader2, LocateFixed, MapPin, Plus, Route } from 'lucide-react';
import { Alert, Badge, Field, Input, Select, cx } from '@/components/ui';
import { isValidStartTime } from '@/constants/resources';
import { StartTimePicker } from '@/features/customer/components/StartTimePicker';
import { useMyOrders } from '@/features/customer/useMyOrders';
import { errorMessage } from '@/services/httpClient';
import { formatDateVN } from '@/services/format';
import type { AddressDetail } from '@/types';
import { ADMIN_AREAS, FLOOR_OPTIONS, HCM, PROPERTY_TYPES } from './constants';
import { currentWard, type RecentAddress, recentAddresses } from './geo';
import { SectionCard } from './parts';
import { type BookingWizard, type StepErrors, minMoveDate } from './useBookingWizard';

/** Ghi chú tùy chọn — gập sau một nút "+ Thêm ghi chú", tự mở nếu đã có nội dung (VD: nháp khôi phục). */
const OptionalNote = ({ label, filled, children }: { label: string; filled: boolean; children: ReactNode }) => {
  const [open, setOpen] = useState(filled);
  if (open) return <>{children}</>;
  return (
    <button
      type="button"
      onClick={() => setOpen(true)}
      className="inline-flex items-center gap-1.5 rounded-lg px-1 py-1 text-sm font-semibold text-slate-600 hover:text-brand"
    >
      <Plus className="size-4" /> {label}
    </button>
  );
};

/** Chọn phường theo vị trí thật của trình duyệt; số nhà khách vẫn tự nhập. */
const LocateButton = ({ onLocated }: { onLocated: (ward: string) => void }) => {
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null);
  const locate = async () => {
    setBusy(true);
    setMessage(null);
    try {
      const ward = await currentWard();
      onLocated(ward);
      setMessage({ ok: true, text: `Phường gần bạn nhất là ${ward.replace(/^(Phường|Xã) /, '')}. Kiểm tra lại rồi nhập số nhà` });
    } catch (e) {
      setMessage({ ok: false, text: e instanceof Error ? e.message : 'Chưa lấy được vị trí' });
    } finally {
      setBusy(false);
    }
  };
  return (
    <div className="flex flex-col items-end gap-1">
      <button
        type="button"
        onClick={() => void locate()}
        disabled={busy}
        className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-600 hover:border-brand hover:text-brand disabled:opacity-60"
      >
        {busy ? <Loader2 className="size-3.5 animate-spin" /> : <LocateFixed className="size-3.5" />} Dùng vị trí hiện tại
      </button>
      {message && <span className={cx('max-w-56 text-right text-[11px]', message.ok ? 'text-emerald-700' : 'text-rose-600')}>{message.text}</span>}
    </div>
  );
};

const AddressSection = ({
  side,
  recent,
  value,
  errors,
  onChange,
}: {
  side: 'from' | 'to';
  recent: RecentAddress[];
  value: AddressDetail;
  errors: StepErrors;
  onChange: (patch: Partial<AddressDetail>) => void;
}) => {
  const isFrom = side === 'from';
  const wards = ADMIN_AREAS[value.province] ?? [];
  const err = (k: string) => errors[`${side}.${k}`] ?? null;
  const isSaved = (a: RecentAddress) => a.street === value.street && a.ward === value.ward && a.province === value.province;

  return (
    <SectionCard
      icon={isFrom ? CircleDot : MapPin}
      tone={isFrom ? 'dark' : 'brand'}
      title={isFrom ? 'Điểm xuất phát (Địa chỉ chuyển đi)' : 'Điểm đến (Địa chỉ chuyển đến)'}
      subtitle={isFrom ? 'Nơi xe sẽ đến bốc xếp đồ đạc' : 'Nơi bàn giao và sắp xếp tài sản hoàn thiện'}
      action={
        isFrom ? (
          <LocateButton onLocated={(ward) => onChange({ province: HCM, ward })} />
        ) : value.ward ? (
          <Badge tone="neutral">{value.ward}</Badge>
        ) : null
      }
    >
      {recent.length > 0 && (
        <div className="flex flex-wrap items-center gap-2">
          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500">
            <Bookmark className="size-3.5" /> Địa chỉ đơn trước:
          </span>
          {recent.map((s) => {
            const sel = isSaved(s);
            return (
              <button
                key={`${s.street}|${s.ward}`}
                type="button"
                aria-pressed={sel}
                onClick={() => onChange(s)}
                className={cx(
                  'rounded-full border px-3 py-1 text-xs font-semibold transition-colors',
                  sel ? 'border-brand bg-orange-50 text-brand' : 'border-slate-200 text-slate-600 hover:border-slate-300',
                )}
              >
                {s.street}, {s.ward.replace(/^(Phường|Xã) /, '')}
              </button>
            );
          })}
        </div>
      )}
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Tỉnh / Thành phố" hint="MoveFlow hiện nhận đơn trong TP.HCM">
          <Input value={value.province} readOnly className="bg-slate-50 text-base text-slate-600 sm:text-sm" />
        </Field>
        <Field label="Phường / Xã *" error={err('ward')}>
          <Select value={value.ward} onChange={(e) => onChange({ ward: e.target.value })} className={cx(err('ward') && 'border-rose-400')}>
            <option value="">Chọn phường / xã</option>
            {wards.map((w) => (
              <option key={w}>{w}</option>
            ))}
          </Select>
        </Field>
      </div>
      <Field label={isFrom ? 'Số nhà & Tên đường chi tiết *' : 'Số nhà & Tên toà nhà chi tiết *'} error={err('street')}>
        <div className="relative">
          <Home className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-slate-400" />
          <Input
            invalid={Boolean(err('street'))}
            value={value.street}
            onChange={(e) => onChange({ street: e.target.value })}
            placeholder={isFrom ? 'VD: 128/4 Ung Văn Khiêm' : 'VD: Căn hộ 14.08, Toà S2.03, KĐT Vinhomes Grand Park'}
            className="pl-10 text-base sm:text-sm"
            autoComplete="street-address"
          />
        </div>
      </Field>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label={isFrom ? 'Loại bất động sản & Lối đi' : 'Loại bất động sản'}>
          <Select value={value.propertyType} onChange={(e) => onChange({ propertyType: e.target.value })}>
            {PROPERTY_TYPES.map((p) => (
              <option key={p.label}>{p.label}</option>
            ))}
          </Select>
        </Field>
        <Field label={isFrom ? 'Tầng lầu bốc dỡ' : 'Tầng lầu bàn giao'}>
          <Select value={value.floor} onChange={(e) => onChange({ floor: e.target.value })}>
            {FLOOR_OPTIONS.map((f) => (
              <option key={f}>{f}</option>
            ))}
          </Select>
        </Field>
      </div>
      <OptionalNote label={isFrom ? 'Thêm ghi chú về hẻm, lối xe vào' : 'Thêm ghi chú ban quản lý & hầm đỗ'} filled={Boolean(value.note)}>
        <Field label={isFrom ? 'Ghi chú vận chuyển điểm đi' : 'Ghi chú ban quản lý & hầm đỗ'}>
          <Input
            autoFocus={!value.note}
            value={value.note}
            onChange={(e) => onChange({ note: e.target.value })}
            placeholder={isFrom ? 'VD: Hẻm 4m xe 1.5 tấn vào được thoải mái, không cấm giờ' : 'VD: Có thang máy hàng 1000kg, cần đăng ký trước với BQL'}
            className="text-base sm:text-sm"
          />
        </Field>
      </OptionalNote>
    </SectionCard>
  );
};

/** Kết quả kiểm lộ trình: km thật từ backend, cờ ngoài vùng phục vụ, được khảo sát tận nơi không. */
const RouteBanner = ({ wizard }: { wizard: BookingWizard }) => {
  const { draft, route, routeInfo } = wizard;
  if (route.loading) {
    return (
      <div className="flex items-center gap-3 rounded-2xl border border-slate-200 bg-white p-4 text-sm text-slate-500">
        <Loader2 className="size-5 shrink-0 animate-spin text-slate-400" /> Đang tính quãng đường…
      </div>
    );
  }
  if (route.error) {
    return (
      <Alert tone="warning" title="Chưa kiểm được lộ trình">
        {errorMessage(route.error)}{' '}
        <button type="button" onClick={route.reload} className="font-semibold underline">
          Thử lại
        </button>
      </Alert>
    );
  }
  if (!routeInfo) {
    return (
      <div className="flex items-center gap-3 rounded-2xl border border-dashed border-slate-200 bg-white p-4 text-sm text-slate-500">
        <Route className="size-5 shrink-0 text-slate-400" /> Nhập đủ hai địa chỉ để hệ thống tính quãng đường.
      </div>
    );
  }
  return (
    <div className="space-y-2">
      <div className="flex items-start gap-3 rounded-2xl border border-orange-200 bg-orange-50/70 p-4">
        <span className="grid size-9 shrink-0 place-items-center rounded-xl bg-brand text-white">
          <Route className="size-[18px]" />
        </span>
        <div className="min-w-0 flex-1 text-sm">
          <p className="font-semibold text-slate-900">
            Quãng đường: <span className="text-brand tabular-nums">{routeInfo.distanceKm} km</span>
          </p>
          <p className="mt-0.5 text-slate-600">
            Tạm tính theo tâm phường đã chọn. {draft.serviceMode === 'FULL_PACKAGE' ? 'Người khảo sát chốt lại số km trước khi gửi báo giá.' : 'Gói thuê xe tính giá theo số km này.'}
          </p>
        </div>
        <Badge tone="brand" icon={CheckCircle2}>Đã định vị</Badge>
      </div>
      {routeInfo.outOfServiceArea && (
        <Alert tone="warning" title="Ngoài bán kính phục vụ">
          Điểm đi hoặc điểm đến cách bãi xe hơn {routeInfo.serviceRadiusKm} km nên báo giá sẽ có phí ngoài vùng.
        </Alert>
      )}
    </div>
  );
};

export const StepLocation = ({ wizard, errors }: { wizard: BookingWizard; errors: StepErrors }) => {
  const { draft, update, updateAddress, routeInfo } = wizard;
  const { orders } = useMyOrders();
  const recent = useMemo(() => recentAddresses(orders), [orders]);

  return (
    <div className="space-y-4">
      <RouteBanner wizard={wizard} />

      <AddressSection side="from" recent={recent} value={draft.from} errors={errors} onChange={(p) => updateAddress('from', p)} />

      <div className="flex justify-center" aria-hidden>
        <span className="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-1.5 text-xs font-semibold text-slate-500 shadow-sm">
          <ArrowDown className="size-3.5 text-brand" />
          Hành trình{routeInfo && <span className="tabular-nums text-slate-900">{routeInfo.distanceKm} km</span>}
          <ArrowDown className="size-3.5 text-brand" />
        </span>
      </div>

      <AddressSection side="to" recent={recent} value={draft.to} errors={errors} onChange={(p) => updateAddress('to', p)} />

      <SectionCard icon={CalendarDays} title="Thời gian vận chuyển dự kiến" subtitle="Chọn ngày và giờ xe chạy để MoveFlow sắp xếp đội xe">
        <div className="grid gap-4 sm:grid-cols-[minmax(0,220px)_1fr]">
          <Field label="Ngày thực hiện dọn nhà *" error={errors.scheduledDate ?? null}>
            <Input
              type="date"
              min={minMoveDate()}
              value={draft.scheduledDate}
              invalid={Boolean(errors.scheduledDate)}
              onChange={(e) => update('scheduledDate', e.target.value)}
              className="text-base sm:text-sm"
            />
          </Field>
          <div>
            <p className="mb-1.5 text-[13px] font-semibold text-slate-700">Giờ xe bắt đầu đi *</p>
            <StartTimePicker value={draft.timeSlot} onChange={(v) => update('timeSlot', v)} error={errors.timeSlot} />
          </div>
        </div>
        {draft.scheduledDate && !errors.scheduledDate && isValidStartTime(draft.timeSlot) && (
          <p className="flex items-center gap-2 rounded-xl bg-emerald-50 px-3 py-2 text-xs font-medium text-emerald-700">
            <CheckCircle2 className="size-4 shrink-0" /> Lịch dự kiến: {formatDateVN(draft.scheduledDate)}, xe bắt đầu lúc {draft.timeSlot}. Điều phối viên sẽ xác nhận xe & nhân sự.
          </p>
        )}
        <label className="flex items-start gap-2.5 text-sm text-slate-700">
          <input type="checkbox" checked={draft.flexibleTime} onChange={(e) => update('flexibleTime', e.target.checked)} className="mt-0.5 size-4 rounded accent-[#FF5A1F]" />
          Tôi chưa cố định giờ chính xác, cần tư vấn thêm
        </label>
        <OptionalNote label="Thêm ghi chú về thời gian & điều phối" filled={Boolean(draft.scheduleNote)}>
          <Field label="Ghi chú thêm về thời gian & điều phối">
            <Input
              autoFocus={!draft.scheduleNote}
              value={draft.scheduleNote}
              onChange={(e) => update('scheduleNote', e.target.value)}
              placeholder="VD: Ưu tiên xe đến đúng 08:30 sáng để kịp giờ vào nhà mới"
              className="text-base sm:text-sm"
            />
          </Field>
        </OptionalNote>
      </SectionCard>
    </div>
  );
};
