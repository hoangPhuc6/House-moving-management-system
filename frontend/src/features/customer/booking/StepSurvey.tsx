import { CalendarDays, CloudUpload, Headset, Info, Loader2, MapPinOff } from 'lucide-react';
import { Alert, Badge, Field, Input, cx } from '@/components/ui';
import { errorMessage } from '@/services/httpClient';
import type { SurveyMethod, SurveyTimeSlot } from '@/features/customer/services/types';
import { SURVEY_METHODS, methodHasAppointment } from './constants';
import { FieldError, SectionCard, choiceClass } from './parts';
import { type BookingWizard, type StepErrors, todayISO } from './useBookingWizard';

const prevDay = (iso: string): string => {
  const [y, m, d] = iso.split('-').map(Number);
  if (!y || !m || !d) return '';
  const dt = new Date(y, m - 1, d - 1);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${dt.getFullYear()}-${p(dt.getMonth() + 1)}-${p(dt.getDate())}`;
};

/** "08:30:00" → "08:30" */
const hhmm = (t: string) => t.slice(0, 5);

export const slotText = (s: SurveyTimeSlot) => `${hhmm(s.startTime)} - ${hhmm(s.endTime)} (${s.label})`;

const METHOD_ORDER: SurveyMethod[] = ['VIDEO_CALL', 'ON_SITE', 'PHOTO'];

/** Hình thức + lịch khảo sát (gói trọn gói). Tận nơi bị khóa khi điểm đi ngoài bán kính khảo sát tận nơi. */
export const SurveySection = ({ wizard, errors }: { wizard: BookingWizard; errors: StepErrors }) => {
  const { draft, update, routeInfo, surveySlots } = wizard;
  const appointment = methodHasAppointment(draft.surveyMethod);
  const onSiteLocked = routeInfo !== null && !routeInfo.onSiteSurveyAllowed;

  return (
    <SectionCard icon={Headset} title="Hình thức khảo sát" subtitle="Miễn phí 100% — không phát sinh chi phí dù không sử dụng dịch vụ" action={<Badge tone="success">0 đ</Badge>}>
      <div className="grid gap-2 md:grid-cols-3" role="radiogroup" aria-label="Hình thức khảo sát">
        {METHOD_ORDER.map((k) => {
          const meta = SURVEY_METHODS[k];
          const sel = draft.surveyMethod === k;
          const disabled = k === 'ON_SITE' && onSiteLocked;
          return (
            <button
              key={k}
              type="button"
              role="radio"
              aria-checked={sel}
              aria-disabled={disabled}
              disabled={disabled}
              onClick={() => update('surveyMethod', k)}
              className={cx(choiceClass(sel), 'flex w-full items-start gap-3 p-4', disabled && 'cursor-not-allowed opacity-50 hover:border-slate-200')}
            >
              <span className={cx('mt-0.5 grid size-5 shrink-0 place-items-center rounded-full border-2', sel ? 'border-brand' : 'border-slate-300')}>
                {sel && <span className="size-2.5 rounded-full bg-brand" />}
              </span>
              <span className="min-w-0 flex-1">
                <span className="flex flex-wrap items-center gap-2 text-sm font-semibold text-slate-900">
                  {meta.title}
                  {meta.badge && <Badge tone={k === 'VIDEO_CALL' ? 'brand' : 'neutral'}>{meta.badge}</Badge>}
                </span>
                <span className="mt-1 block text-[13px] leading-relaxed text-slate-500">{meta.desc}</span>
                <span className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs font-medium text-slate-500">
                  {meta.meta.map((m) => (
                    <span key={m} className="inline-flex items-center gap-1">
                      <meta.icon className="size-3.5 text-slate-400" /> {m}
                    </span>
                  ))}
                </span>
              </span>
            </button>
          );
        })}
      </div>
      {onSiteLocked && routeInfo && (
        <p className="flex items-start gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2.5 text-xs text-amber-900">
          <MapPinOff className="mt-0.5 size-4 shrink-0 text-amber-600" /> Điểm đi cách bãi xe {routeInfo.depotToPickupKm} km, ngoài bán kính khảo sát tận nơi{' '}
          {routeInfo.freeSurveyRadiusKm} km. Bạn chọn Video Call hoặc Gửi ảnh nhé.
        </p>
      )}
      <FieldError message={errors.surveyMethod} />

      {appointment ? (
        <div className="space-y-3 rounded-2xl bg-slate-50 p-4">
          <p className="flex items-center gap-2 text-[13px] font-semibold text-slate-700">
            <CalendarDays className="size-4 text-slate-500" /> {draft.surveyMethod === 'ON_SITE' ? 'Lịch hẹn chuyên viên đến khảo sát' : 'Lịch hẹn gọi video khảo sát'}
          </p>
          <Field label="Ngày khảo sát *" hint="Trước ngày chuyển nhà ít nhất 1 ngày" error={errors.surveyDate ?? null} className="sm:max-w-xs">
            <Input
              type="date"
              min={todayISO()}
              max={draft.scheduledDate ? prevDay(draft.scheduledDate) : undefined}
              value={draft.surveyDate}
              invalid={Boolean(errors.surveyDate)}
              onChange={(e) => update('surveyDate', e.target.value)}
              className="text-base sm:text-sm"
            />
          </Field>
          <div>
            <p className="mb-2 text-[13px] font-medium text-slate-700">Khung giờ *</p>
            {surveySlots.loading && (
              <p className="flex items-center gap-2 text-sm text-slate-500">
                <Loader2 className="size-4 animate-spin" /> Đang tải khung giờ…
              </p>
            )}
            {Boolean(surveySlots.error) && <Alert tone="danger" title="Không tải được khung giờ khảo sát">{errorMessage(surveySlots.error)}</Alert>}
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
              {(surveySlots.data ?? []).map((s) => {
                const sel = draft.surveyTimeSlotId === s.id;
                return (
                  <button
                    key={s.id}
                    type="button"
                    aria-pressed={sel}
                    onClick={() => update('surveyTimeSlotId', s.id)}
                    className={cx(
                      'min-h-11 rounded-xl border px-3 py-2 text-xs font-semibold tabular-nums transition-colors',
                      sel ? 'border-slate-900 bg-slate-900 text-white' : 'border-slate-200 bg-white text-slate-700 hover:border-slate-300',
                    )}
                  >
                    {slotText(s)}
                  </button>
                );
              })}
            </div>
            <FieldError message={errors.surveyTimeSlotId} />
          </div>
          <p className="flex items-center gap-1.5 text-xs text-slate-500">
            <Info className="size-3.5 shrink-0" /> Chuyên viên gọi xác nhận lịch hẹn qua số điện thoại bạn khai báo.
          </p>
        </div>
      ) : (
        <p className="flex items-start gap-2 rounded-xl border border-blue-200 bg-blue-50/60 px-3 py-2.5 text-xs text-blue-900">
          <CloudUpload className="mt-0.5 size-4 shrink-0 text-blue-600" /> Sau khi gửi yêu cầu, vào trang chi tiết đơn để tải ảnh / video phòng ốc, đồ lớn và lối đi.
          Chuyên viên lập báo giá dựa trên nội dung bạn gửi.
        </p>
      )}
    </SectionCard>
  );
};
