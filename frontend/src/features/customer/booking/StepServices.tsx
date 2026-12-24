import { CheckCircle2, Clock, Info, Layers, Loader2, ShieldCheck, Sparkles, Truck, Users } from 'lucide-react';
import { Alert, Badge, Card, SwitchTrack, cx } from '@/components/ui';
import { errorMessage } from '@/services/httpClient';
import type { CatalogServiceType, ServiceMode } from '@/features/customer/services/types';
import { usePolicies } from '@/hooks/usePolicies';
import { formatVND } from '@/services/format';
import { PACKING_LABEL, RENTAL_HOURS, SERVICE_MODES } from './constants';
import { CompactStepper, FieldError, SectionCard, choiceClass } from './parts';
import { PriceBreakdown } from './PriceBreakdown';
import { SurveySection } from './StepSurvey';
import { VoucherSection } from './VoucherSection';
import type { BookingWizard, ServiceOption, StepErrors } from './useBookingWizard';

const LoadingRow = ({ label }: { label: string }) => (
  <p className="flex items-center gap-2 text-sm text-slate-500">
    <Loader2 className="size-4 animate-spin" /> {label}
  </p>
);

const formatHours = (h: number) => `${String(h).replace('.', ',')} giờ`;

/** Gói chỉ thuê xe: chọn loại xe + số xe, số người bốc vác (gồm tài xế), số giờ thuê. */
const VehicleSection = ({ wizard, errors }: { wizard: BookingWizard; errors: StepErrors }) => {
  const { draft, update, vehicleTypes, setVehicleQty, maxWorkers } = wizard;
  return (
    <SectionCard
      id="vehicle"
      icon={Truck}
      tone="brand"
      title="Chọn xe, người bốc vác & giờ thuê"
      subtitle="Tiền lái xe đã nằm trong giá xe; mỗi xe có 1 tài xế"
      action={<Badge tone="neutral">Bắt buộc</Badge>}
    >
      {vehicleTypes.loading && <LoadingRow label="Đang tải bảng giá xe…" />}
      {Boolean(vehicleTypes.error) && <Alert tone="danger" title="Không tải được danh sách xe">{errorMessage(vehicleTypes.error)}</Alert>}
      <ul className="grid gap-2 sm:grid-cols-3">
        {(vehicleTypes.data ?? []).map((v) => {
          const qty = draft.vehicleQty[v.id] ?? 0;
          const firstTier = v.priceTiers[0];
          return (
            <li key={v.id} className={cx(choiceClass(qty > 0), 'flex flex-col gap-2 p-4')}>
              <div>
                <p className="text-sm font-semibold text-slate-900">{v.name}</p>
                {v.description && <p className="mt-0.5 text-xs leading-relaxed text-slate-500">{v.description}</p>}
              </div>
              <p className="text-sm font-bold tabular-nums text-slate-900">
                Từ {formatVND(v.minFare)} <span className="text-xs font-medium text-slate-500">/ chuyến</span>
              </p>
              {firstTier && (
                <p className="text-[11px] text-slate-500 tabular-nums">
                  {formatVND(firstTier.pricePerKm)}/km đầu • tối đa {v.maxWorkers} người / xe
                </p>
              )}
              <div className="mt-auto flex items-center justify-between gap-2 pt-1">
                <span className="text-xs font-medium text-slate-500">Số xe</span>
                <CompactStepper value={qty} onChange={(n) => setVehicleQty(v.id, n)} label={`xe ${v.name}`} max={20} />
              </div>
            </li>
          );
        })}
      </ul>
      <FieldError message={errors.vehicles} />

      <div className="grid gap-3 sm:grid-cols-2">
        <div className={cx('flex items-center gap-3 rounded-xl border p-3.5', draft.workers > 0 ? 'border-brand/40 bg-orange-50/40' : 'border-slate-200')}>
          <span className={cx('grid size-9 shrink-0 place-items-center rounded-lg', draft.workers > 0 ? 'bg-brand text-white' : 'bg-slate-100 text-slate-500')}>
            <Users className="size-[18px]" />
          </span>
          <div className="min-w-0 flex-1">
            <p className="text-sm font-semibold text-slate-900">Người bốc vác</p>
            <p className="mt-0.5 text-xs leading-relaxed text-slate-500">
              {maxWorkers > 0 ? `Gồm tài xế, tối đa ${maxWorkers} người. 0 = bạn tự khiêng vác.` : 'Chọn xe trước.'}
            </p>
          </div>
          <CompactStepper value={draft.workers} onChange={(n) => update('workers', n)} label="người bốc vác" max={maxWorkers} />
        </div>

        <div className="flex items-center gap-3 rounded-xl border border-slate-200 p-3.5">
          <span className="grid size-9 shrink-0 place-items-center rounded-lg bg-slate-100 text-slate-500">
            <Clock className="size-[18px]" />
          </span>
          <div className="min-w-0 flex-1">
            <p className="text-sm font-semibold text-slate-900">Số giờ thuê</p>
            <p className="mt-0.5 text-xs leading-relaxed text-slate-500">Từ lúc bốc ở điểm đi tới lúc dỡ xong ở điểm đến.</p>
          </div>
          <div className="flex h-8 shrink-0 items-stretch overflow-hidden rounded-lg border border-slate-200 bg-white">
            <button
              type="button"
              className="w-8 text-base font-semibold text-slate-600 hover:bg-slate-50 disabled:text-slate-300"
              onClick={() => update('rentalHours', Math.max(RENTAL_HOURS.min, draft.rentalHours - RENTAL_HOURS.step))}
              disabled={draft.rentalHours <= RENTAL_HOURS.min}
              aria-label="Giảm giờ thuê"
            >
              −
            </button>
            <span className="grid min-w-16 place-items-center border-x border-slate-200 px-2 text-sm font-semibold tabular-nums text-slate-900">
              {formatHours(draft.rentalHours)}
            </span>
            <button
              type="button"
              className="w-8 text-base font-semibold text-slate-600 hover:bg-slate-50 disabled:text-slate-300"
              onClick={() => update('rentalHours', Math.min(RENTAL_HOURS.max, draft.rentalHours + RENTAL_HOURS.step))}
              disabled={draft.rentalHours >= RENTAL_HOURS.max}
              aria-label="Tăng giờ thuê"
            >
              +
            </button>
          </div>
        </div>
      </div>
      <FieldError message={errors.rentalHours} />
    </SectionCard>
  );
};

/** Giá thuê xe tính ngay theo bảng giá hiện tại (POST /pricing/truck-only/estimate). */
export const TruckOnlyEstimateCard = ({ wizard, compact = false }: { wizard: BookingWizard; compact?: boolean }) => {
  const { estimate, estimateFresh, selectedVehicles, routeInfo, voucher } = wizard;
  const voucherPreview = voucher.status === 'valid' && voucher.discount !== null ? { code: voucher.code, discount: voucher.discount } : null;
  if (!routeInfo || selectedVehicles.length === 0) {
    return compact ? null : (
      <Card className="text-sm text-slate-500">Chọn xe để xem giá ngay.</Card>
    );
  }
  if (estimate.error && estimateFresh) {
    return (
      <Alert tone="warning" title="Chưa tính được giá">
        {errorMessage(estimate.error)}
      </Alert>
    );
  }
  if (!estimate.data) return <Card><LoadingRow label="Đang tính giá…" /></Card>;
  return (
    <Card className={cx('space-y-3', (!estimateFresh || estimate.loading) && 'opacity-60')}>
      <p className="flex items-center justify-between gap-2 text-sm font-semibold text-slate-900">
        Giá thuê xe
        {(!estimateFresh || estimate.loading) && <Loader2 className="size-4 animate-spin text-slate-400" />}
      </p>
      <PriceBreakdown result={estimate.data} compact={compact} voucher={voucherPreview} />
    </Card>
  );
};

/** Chỉ thuê xe: vật tư mua kèm, tính tiền ngay nên phải có số lượng. */
const ServiceRows = ({ wizard, group }: { wizard: BookingWizard; group: CatalogServiceType }) => {
  const { draft, setServiceQty } = wizard;
  return (
    <ul className="space-y-2">
      {group.services
        .filter((s) => s.isActive)
        .map((s) => {
          const qty = draft.serviceQty[s.id] ?? 0;
          return (
            <li key={s.id} className={cx('flex items-center gap-3 rounded-xl border bg-white p-3.5 transition-colors', qty > 0 ? 'border-brand/40 bg-orange-50/40' : 'border-slate-200')}>
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold text-slate-900">{s.name}</p>
                {s.description && <p className="mt-0.5 text-xs leading-relaxed text-slate-500">{s.description}</p>}
                <p className="mt-1.5 flex items-center gap-1 text-[11px] font-medium text-slate-400">
                  <Info className="size-3" /> {formatVND(s.basePrice)} / {s.unit}
                </p>
              </div>
              <CompactStepper value={qty} onChange={(n) => setServiceQty(s.id, n)} label={s.name} max={1000} />
            </li>
          );
        })}
    </ul>
  );
};

/** "18.000 đ đến 32.000 đ / thùng" khi một công tắc gồm nhiều cỡ. */
const optionPrice = (o: ServiceOption): string => {
  const prices = o.services.map((s) => Number(s.basePrice));
  const [min, max] = [Math.min(...prices), Math.max(...prices)];
  return `${min === max ? formatVND(min) : `${formatVND(min)} đến ${formatVND(max)}`} / ${o.services[0]!.unit}`;
};

/** Trọn gói: mỗi tiện ích một công tắc, bấm cả dòng để bật / tắt. */
const OptionRows = ({ wizard, group }: { wizard: BookingWizard; group: CatalogServiceType }) => (
  <ul className="space-y-2">
    {wizard.serviceOptions
      .filter((o) => o.group === group.code)
      .map((o) => (
        <li key={o.key}>
          <button
            type="button"
            role="switch"
            aria-checked={o.on}
            aria-label={o.name}
            onClick={() => wizard.toggleWanted(o.key)}
            className={cx(
              'flex w-full items-center gap-4 rounded-xl border p-3.5 text-left transition-colors focus-visible:ring-4 focus-visible:ring-brand/20 focus-visible:outline-none',
              o.on ? 'border-brand/40 bg-orange-50/40' : 'border-slate-200 bg-white hover:border-slate-300',
            )}
          >
            <span className="min-w-0 flex-1">
              <span className="block text-sm font-semibold text-slate-900">{o.name}</span>
              {o.description && <span className="mt-0.5 block text-xs leading-relaxed text-slate-500">{o.description}</span>}
              <span className="mt-1.5 flex items-center gap-1 text-[11px] font-medium text-slate-500">
                <Info className="size-3 shrink-0" /> {optionPrice(o)}
              </span>
            </span>
            <SwitchTrack checked={o.on} />
          </button>
        </li>
      ))}
  </ul>
);

export const StepServices = ({ wizard, errors }: { wizard: BookingWizard; errors: StepErrors }) => {
  const { claimWindowHours } = usePolicies();
  const { draft, update, catalog, selectableGroups } = wizard;
  const truckOnly = draft.serviceMode === 'TRUCK_ONLY';

  return (
    <div className="space-y-4">
      <SectionCard icon={Layers} tone="brand" title="Nhóm dịch vụ cốt lõi" subtitle="Chọn 1 hình thức chính phù hợp với nhu cầu của bạn" action={<Badge tone="neutral">Chọn 1</Badge>}>
        <div className="grid gap-3 md:grid-cols-2" role="radiogroup" aria-label="Hình thức chuyển nhà">
          {(Object.keys(SERVICE_MODES) as ServiceMode[]).map((m) => {
            const meta = SERVICE_MODES[m];
            const sel = draft.serviceMode === m;
            return (
              <button key={m} type="button" role="radio" aria-checked={sel} onClick={() => update('serviceMode', m)} className={cx(choiceClass(sel), 'flex flex-col p-5')}>
                <div className="flex w-full items-start justify-between gap-3">
                  <span className={cx('grid size-11 place-items-center rounded-xl', sel ? 'bg-brand text-white' : 'bg-slate-100 text-slate-500')}>
                    <meta.icon className="size-5" />
                  </span>
                  <span className="flex items-center gap-2">
                    <Badge tone={m === 'FULL_PACKAGE' ? 'brand' : 'neutral'}>{meta.badge}</Badge>
                    <span className={cx('grid size-5 place-items-center rounded-full border-2', sel ? 'border-brand' : 'border-slate-300')}>
                      {sel && <span className="size-2.5 rounded-full bg-brand" />}
                    </span>
                  </span>
                </div>
                <p className="mt-4 text-base font-semibold text-slate-900">{meta.title}</p>
                <p className="mt-1 text-sm leading-relaxed text-slate-500">{meta.desc}</p>
                <ul className="mt-3 space-y-1.5">
                  {meta.perks.map((p) => (
                    <li key={p} className="flex items-start gap-2 text-[13px] text-slate-600">
                      <CheckCircle2 className={cx('mt-0.5 size-4 shrink-0', sel ? 'text-brand' : 'text-slate-400')} /> {p}
                    </li>
                  ))}
                </ul>
                <p className="mt-4 w-full rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-500">
                  Chi phí dịch vụ:{' '}
                  <span className="font-semibold text-slate-800">{m === 'FULL_PACKAGE' ? 'Báo giá sau khảo sát thực tế' : 'Xem giá ngay khi chọn xe'}</span>
                </p>
              </button>
            );
          })}
        </div>
        {!truckOnly && (
          <p className="flex items-start gap-2 rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-600">
            <Truck className="mt-0.5 size-4 shrink-0 text-slate-500" /> Loại xe & số nhân sự sẽ do chuyên viên đề xuất sau khi khảo sát. Gói trọn gói chưa có giá lúc đặt.
          </p>
        )}
      </SectionCard>

      {truckOnly && <VehicleSection wizard={wizard} errors={errors} />}

      <SectionCard
        icon={Sparkles}
        title={truckOnly ? 'Vật tư đóng gói mua kèm' : 'Tiện ích bổ sung mong muốn'}
        subtitle={truckOnly ? 'Không bắt buộc — bán đứt, tính luôn vào giá thuê xe' : 'Bật những thứ bạn cần. Chuyên viên chốt số lượng và giá khi khảo sát'}
        action={<Badge tone="neutral">Chọn nhiều</Badge>}
      >
        {catalog.loading && <LoadingRow label="Đang tải danh mục dịch vụ…" />}
        {Boolean(catalog.error) && <Alert tone="danger" title="Không tải được danh mục dịch vụ">{errorMessage(catalog.error)}</Alert>}
        {selectableGroups.map((g) => (
          <div key={g.id}>
            <p className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-slate-500">{!truckOnly && g.code === 'PACKING' ? PACKING_LABEL : g.name}</p>
            {truckOnly ? <ServiceRows wizard={wizard} group={g} /> : <OptionRows wizard={wizard} group={g} />}
          </div>
        ))}
        {!truckOnly && (
          <p className="flex items-center gap-2 rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-600">
            <CheckCircle2 className="size-4 shrink-0 text-emerald-600" /> Gói trọn gói đã gồm nhân viên bốc xếp — không cần chọn thêm.
          </p>
        )}
      </SectionCard>

      <VoucherSection wizard={wizard} errors={errors} />

      {truckOnly ? <div className="lg:hidden"><TruckOnlyEstimateCard wizard={wizard} /></div> : <SurveySection wizard={wizard} errors={errors} />}

      {!truckOnly && (
        <div className="flex items-start gap-4 rounded-2xl border border-emerald-200 bg-emerald-50/70 p-5">
          <span className="grid size-11 shrink-0 place-items-center rounded-xl bg-white text-emerald-600 ring-1 ring-emerald-200">
            <ShieldCheck className="size-5" />
          </span>
          <div className="text-sm">
            <p className="font-semibold text-emerald-950">Được khiếu nại trong {claimWindowHours} giờ sau khi bàn giao</p>
            <p className="mt-0.5 text-emerald-900/80">
              Tình trạng đồ đạc được ghi lại lúc bốc và lúc giao. Gói trọn gói được khiếu nại hư hỏng trong {claimWindowHours} giờ kể từ khi bạn xác nhận quyết toán.
            </p>
          </div>
        </div>
      )}
    </div>
  );
};
