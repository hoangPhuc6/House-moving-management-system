import { useState } from 'react';
import { CalendarSearch, Loader2, MapPin, Phone, RefreshCw, UserX } from 'lucide-react';
import { Alert, Badge, Button, Card, Field, Modal, cx } from '@/components/ui';
import { SURVEY_METHOD_LABEL, SURVEY_STATUS, formatDate, formatDateTime } from '@/features/customer/bookings/status';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { FieldSurvey } from '@/features/staff/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { QuoteBuilder } from './QuoteBuilder';
import { SurveyItems } from './SurveyItems';
import { SurveyPhotos } from './SurveyPhotos';

const HOUSE = { GROUND_FLOOR: 'Nhà mặt đất', APARTMENT: 'Chung cư', DEEP_ALLEY: 'Hẻm sâu' } as const;

/** Ngày còn xe và người quanh ngày khách muốn chuyển, để thương lượng trước khi gửi báo giá. */
const ResourceDays = ({ survey }: { survey: FieldSurvey }) => {
  const res = useApiQuery((s) => surveyorApi.resourceAvailability(survey.id, {}, s), [survey.id]);
  const desired = survey.booking.desiredStartAt.slice(0, 10);
  return (
    <div className="space-y-3">
      <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
        <CalendarSearch className="size-4 text-brand" /> Ngày còn xe & người
      </p>
      {res.error ? (
        <Alert tone="danger" title="Không tải được">{errorMessage(res.error)}</Alert>
      ) : !res.data ? (
        <p className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải…
        </p>
      ) : (
        <div className="overflow-x-auto rounded-xl border border-slate-200">
          <table className="w-full min-w-[480px] text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold text-slate-500">
              <tr>
                <th className="px-3 py-2">Ngày</th>
                <th className="px-3 py-2">Người rảnh</th>
                {res.data.days[0]?.vehicles.map((v) => (
                  <th key={v.vehicleTypeId} className="px-3 py-2">
                    {v.vehicleTypeName}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {res.data.days.map((day) => (
                <tr key={day.date} className={cx(day.date === desired && 'bg-brand/5 font-semibold')}>
                  <td className="px-3 py-2 whitespace-nowrap">
                    {formatDate(day.date)}
                    {day.date === desired && <span className="ml-1 text-xs text-brand">(khách muốn)</span>}
                  </td>
                  <td className={cx('px-3 py-2 tabular-nums', day.availableStaff === 0 && 'text-rose-600')}>
                    {day.availableStaff}/{day.totalStaff}
                  </td>
                  {day.vehicles.map((v) => (
                    <td key={v.vehicleTypeId} className={cx('px-3 py-2 tabular-nums', v.available === 0 && 'text-rose-600')}>
                      {v.available}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};

const FailModal = ({ surveyId, onClose, onDone }: { surveyId: number; onClose: () => void; onDone: () => void }) => {
  const { dispatch } = useApp();
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const submit = async () => {
    if (!reason.trim()) {
      setError('Nhập lý do');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await surveyorApi.fail(surveyId, reason);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã báo không khảo sát được, Điều phối sẽ xếp lại' });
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
      tone="danger"
      title="Không khảo sát được?"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button variant="danger" onClick={() => void submit()} disabled={saving}>
            {saving ? 'Đang gửi…' : 'Xác nhận'}
          </Button>
        </>
      }
    >
      <div className="space-y-3 text-sm">
        <p className="text-slate-600">Lịch này sẽ hủy, hệ thống tạo lần khảo sát mới để Điều phối hẹn lại với khách.</p>
        <Field label="Lý do *">
          <textarea
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            rows={3}
            maxLength={500}
            className="w-full rounded-xl border border-slate-200 bg-white p-3 text-sm text-slate-900 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none"
            placeholder="VD: Khách vắng nhà, gọi 3 lần không nghe máy"
          />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

/** Chi tiết một lần khảo sát của người khảo sát (F-08). */
export const SurveyorDetail = ({ surveyId }: { surveyId: number }) => {
  const survey = useApiQuery((s) => surveyorApi.get(surveyId, s), [surveyId]);
  const [failing, setFailing] = useState(false);
  if (survey.error) {
    return (
      <Alert tone="danger" title="Không tải được lịch khảo sát" action={<Button size="sm" variant="secondary" icon={RefreshCw} onClick={survey.reload}>Thử lại</Button>}>
        {errorMessage(survey.error)}
      </Alert>
    );
  }
  const s = survey.data;
  if (!s) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải…
      </p>
    );
  }
  const open = s.status === 'ASSIGNED';
  const r = s.route;

  return (
    <div className="space-y-4">
      <Card className="space-y-3">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">{SURVEY_METHOD_LABEL[s.surveyMethod]}</p>
            <h1 className="text-2xl font-bold text-slate-900">{s.booking.bookingCode}</h1>
            <p className="text-xs text-slate-500">
              {s.surveyMethod === 'PHOTO' ? 'Khách tự gửi ảnh' : `${formatDate(s.surveyDate)}${s.timeSlot ? ` • ${s.timeSlot.label} ${s.timeSlot.startTime}–${s.timeSlot.endTime}` : ''}`} • khách muốn chuyển{' '}
              {formatDateTime(s.booking.desiredStartAt)}
            </p>
          </div>
          <Badge tone={SURVEY_STATUS[s.status].tone}>{SURVEY_STATUS[s.status].label}</Badge>
        </div>
        <div className="grid gap-2 text-sm sm:grid-cols-2">
          <a href={`tel:${s.booking.contactPhone}`} className="flex items-center gap-2 text-slate-700 hover:text-brand">
            <Phone className="size-4 text-slate-400" /> {s.booking.contactName} • {s.booking.contactPhone}
          </a>
        </div>
        {r && (
          <ul className="space-y-1.5 text-sm">
            {[
              { k: 'Điểm đi', a: r.pickupAddress, h: r.pickupHouseType, f: r.pickupFloor, n: r.pickupNote },
              { k: 'Điểm đến', a: r.dropoffAddress, h: r.dropoffHouseType, f: r.dropoffFloor, n: r.dropoffNote },
            ].map((p) => (
              <li key={p.k} className="flex gap-2">
                <MapPin className="mt-0.5 size-4 shrink-0 text-slate-400" />
                <span>
                  <b className="font-semibold text-slate-900">{p.k}:</b> {p.a} <span className="text-xs text-slate-500">• {HOUSE[p.h]} • {p.f} lầu{p.n && <> • {p.n}</>}</span>
                </span>
              </li>
            ))}
            {r.estimatedDistanceKm != null && <li className="text-xs text-slate-500">Quãng đường ~{r.estimatedDistanceKm} km</li>}
          </ul>
        )}
        {s.assignNote && <Alert tone="info" title="Ghi chú từ Điều phối">{s.assignNote}</Alert>}
        {s.booking.note && <p className="whitespace-pre-line rounded-xl border border-slate-200 px-3 py-2 text-xs text-slate-600">Khách dặn: {s.booking.note}</p>}
        {s.status === 'SUBMITTED' && <Alert tone="success" title="Đã gửi báo giá, lần khảo sát đã chốt" />}
        {open && (
          <div className="flex justify-end">
            <Button size="sm" variant="ghost" icon={UserX} onClick={() => setFailing(true)}>
              Không khảo sát được
            </Button>
          </div>
        )}
      </Card>

      <Card>
        <SurveyItems surveyId={s.id} items={s.items} editable={open} onChanged={survey.reload} />
      </Card>
      <Card>
        <SurveyPhotos surveyId={s.id} editable={open} />
      </Card>
      {open && (
        <>
          <Card>
            <ResourceDays survey={s} />
          </Card>
          <Card>
            <QuoteBuilder survey={s} onSent={survey.reload} />
          </Card>
        </>
      )}
      {failing && <FailModal surveyId={s.id} onClose={() => setFailing(false)} onDone={survey.reload} />}
    </div>
  );
};
