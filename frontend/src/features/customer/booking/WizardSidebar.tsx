import { BadgeCheck, Clock, Phone, Route, ShieldCheck, Wallet } from 'lucide-react';
import { Card } from '@/components/ui';
import { usePolicies } from '@/hooks/usePolicies';
import { formatDateVN } from '@/services/format';
import { HOTLINE } from './constants';
import { EditLink } from './parts';
import { TruckOnlyEstimateCard } from './StepServices';
import type { BookingWizard } from './useBookingWizard';

export const WizardSidebar = ({ wizard, step, onEdit }: { wizard: BookingWizard; step: number; onEdit: (s: number) => void }) => {
  const { draft, fromAddress, toAddress, routeInfo, selectedServices, serviceOptions, selectedVehicles } = wizard;
  const { freeSurveyRadiusKm } = usePolicies();
  const hasRoute = Boolean(draft.from.street.trim() || draft.to.street.trim());
  const truckOnly = draft.serviceMode === 'TRUCK_ONLY';
  const chosen = [
    ...(truckOnly ? selectedVehicles.map((v) => `${v.type.name} ×${v.quantity}`) : []),
    ...(truckOnly ? selectedServices.map((s) => `${s.service.name} ×${s.quantity}`) : serviceOptions.filter((o) => o.on).map((o) => o.name)),
  ];

  return (
    <div className="space-y-4">
      {hasRoute && step > 0 && (
        <Card className="space-y-4">
          <div className="flex items-center justify-between gap-2">
            <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
              <Route className="size-4 text-brand" /> Lộ trình đã chọn
            </p>
            <EditLink onClick={() => onEdit(0)} />
          </div>
          <ol className="relative space-y-4 pl-5">
            <span aria-hidden className="absolute top-1.5 bottom-1.5 left-[5px] w-px bg-slate-200" />
            <li className="relative">
              <span className="absolute top-1 -left-5 size-2.5 rounded-full bg-slate-900 ring-4 ring-white" />
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">Điểm đón đi</p>
              <p className="text-sm font-semibold text-slate-900">{fromAddress || '—'}</p>
            </li>
            <li className="relative">
              <span className="absolute top-1 -left-5 size-2.5 rounded-full bg-brand ring-4 ring-white" />
              <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">Điểm đón đến</p>
              <p className="text-sm font-semibold text-slate-900">{toAddress || '—'}</p>
            </li>
          </ol>
          <div className="grid grid-cols-2 gap-2 rounded-xl bg-slate-50 p-3 text-xs">
            <div>
              <p className="text-slate-500">Khoảng cách</p>
              <p className="font-semibold text-slate-900 tabular-nums">{routeInfo ? `${routeInfo.distanceKm} km` : '—'}</p>
            </div>
            <div>
              <p className="text-slate-500">Thời gian hẹn</p>
              <p className="font-semibold text-slate-900 tabular-nums">
                {formatDateVN(draft.scheduledDate)} • {draft.timeSlot}
              </p>
            </div>
          </div>
          {step >= 2 && chosen.length > 0 && (
            <div className="border-t border-slate-100 pt-3">
              <p className="mb-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">Dịch vụ đã chọn ({chosen.length})</p>
              <ul className="space-y-1 text-xs text-slate-700">
                {chosen.map((s) => (
                  <li key={s} className="flex items-center gap-1.5">
                    <BadgeCheck className="size-3.5 shrink-0 text-brand" /> {s}
                  </li>
                ))}
              </ul>
            </div>
          )}
        </Card>
      )}

      {step >= 1 && truckOnly && (
        <div className="hidden lg:block">
          <TruckOnlyEstimateCard wizard={wizard} compact={step >= 2} />
        </div>
      )}
      {step >= 1 && !truckOnly && (
        <Card className="space-y-1.5">
          <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
            <Wallet className="size-4 text-brand" /> Chi phí
          </p>
          <p className="text-[13px] leading-relaxed text-slate-500">
            Gói trọn gói chưa có giá lúc đặt. Báo giá chi tiết gửi bạn sau khảo sát. Khảo sát tận nơi miễn phí khi điểm đi cách bãi xe trong {String(freeSurveyRadiusKm).replace('.', ',')} km; xa hơn thì khảo sát qua video call hoặc ảnh, cũng miễn phí.
          </p>
        </Card>
      )}

      <Card className="flex items-center gap-3">
        <span className="grid size-11 shrink-0 place-items-center rounded-xl bg-orange-50 text-brand ring-1 ring-brand/15">
          <Phone className="size-5" />
        </span>
        <div className="min-w-0 flex-1">
          <p className="text-xs text-slate-500">Tư vấn viên trực tuyến (24/7)</p>
          <p className="text-lg font-bold text-slate-900 tabular-nums">{HOTLINE.display}</p>
        </div>
        <a href={HOTLINE.tel} className="inline-flex h-9 items-center rounded-xl bg-slate-900 px-3.5 text-xs font-semibold text-white hover:bg-slate-800">
          Gọi ngay
        </a>
      </Card>

      {step === 0 && (
        <div className="grid grid-cols-3 gap-2">
          {[
            { icon: ShieldCheck, t: 'Có bồi thường', d: 'Theo ảnh lúc bốc và giao' },
            { icon: Clock, t: 'Dời lịch miễn phí', d: 'Gửi yêu cầu, điều phối duyệt' },
            { icon: Wallet, t: 'Minh bạch giá', d: 'Không phí ẩn' },
          ].map((x) => (
            <Card key={x.t} padded={false} className="px-2 py-3 text-center">
              <x.icon className="mx-auto size-5 text-brand" />
              <p className="mt-1.5 text-[11px] font-semibold text-slate-900">{x.t}</p>
              <p className="text-[10px] text-slate-500">{x.d}</p>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
};
