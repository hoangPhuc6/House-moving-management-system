import { Link } from 'react-router-dom';
import { AlertTriangle, Camera, ChevronRight, ClipboardList, Loader2, RefreshCw } from 'lucide-react';
import { Alert, Badge, Button, Card, EmptyState } from '@/components/ui';
import { SURVEY_METHOD_LABEL, SURVEY_STATUS, formatDate, formatDateTime } from '@/features/customer/bookings/status';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { SurveySummary } from '@/features/staff/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';

const when = (s: SurveySummary) =>
  s.surveyMethod === 'PHOTO' ? 'Khảo sát qua ảnh khách gửi' : `${formatDate(s.surveyDate)}${s.timeSlot ? ` • ${s.timeSlot.label} ${s.timeSlot.startTime}–${s.timeSlot.endTime}` : ''}`;

const Row = ({ s }: { s: SurveySummary }) => (
  <li>
    <Link to={ROUTES.staff.surveyDetail(s.id)} className="flex items-center gap-3 px-4 py-3 text-sm hover:bg-slate-50">
      <div className="min-w-0 flex-1">
        <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-900">
          {s.bookingCode}
          <Badge tone={SURVEY_STATUS[s.status].tone}>{SURVEY_STATUS[s.status].label}</Badge>
          {s.departureSoon && s.status === 'ASSIGNED' && (
            <Badge tone="danger" icon={AlertTriangle}>
              Sắp tới giờ chuyển
            </Badge>
          )}
        </p>
        <p className="text-xs text-slate-500">
          {SURVEY_METHOD_LABEL[s.surveyMethod]} • {when(s)}
        </p>
        <p className="truncate text-xs text-slate-500">
          {s.contactName} • {s.contactPhone} • {s.pickupAddress}
        </p>
        <p className="text-xs text-slate-400">Khách muốn chuyển {formatDateTime(s.desiredStartAt)}</p>
      </div>
      <span className="inline-flex items-center gap-1 text-xs text-slate-500">
        <Camera className="size-3.5" /> {s.attachmentCount}
      </span>
      <ChevronRight className="size-4 text-slate-400" />
    </Link>
  </li>
);

/** Lịch khảo sát của tôi (F-08): việc đang được phân và lịch 7 ngày tới (gồm lịch đã nộp). */
export const SurveyorList = () => {
  const work = useApiQuery((s) => surveyorApi.myWork(s), []);
  const upcoming = useApiQuery((s) => surveyorApi.list({}, s), []);
  const reload = () => {
    work.reload();
    upcoming.reload();
  };
  const done = (upcoming.data ?? []).filter((s) => s.status !== 'ASSIGNED');

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div>
          <h1 className="text-xl font-bold text-slate-900">Khảo sát</h1>
          <p className="text-sm text-slate-500">Lập danh sách đồ, chụp ảnh, xem ngày còn xe và gửi báo giá cho khách.</p>
        </div>
        <Button variant="secondary" size="sm" icon={RefreshCw} onClick={reload} disabled={work.loading}>
          Làm mới
        </Button>
      </div>

      <Card padded={false}>
        <p className="border-b border-slate-100 px-4 py-3 text-sm font-semibold text-slate-900">Đang được phân ({work.data?.length ?? '…'})</p>
        {work.error ? (
          <div className="p-4">
            <Alert tone="danger" title="Không tải được lịch">{errorMessage(work.error)}</Alert>
          </div>
        ) : !work.data ? (
          <p className="flex items-center gap-2 p-4 text-sm text-slate-500">
            <Loader2 className="size-4 animate-spin" /> Đang tải…
          </p>
        ) : work.data.length === 0 ? (
          <div className="p-4">
            <EmptyState icon={ClipboardList} title="Chưa có lịch khảo sát nào được phân" />
          </div>
        ) : (
          <ul className="divide-y divide-slate-100">
            {work.data.map((s) => (
              <Row key={s.id} s={s} />
            ))}
          </ul>
        )}
      </Card>

      {done.length > 0 && (
        <Card padded={false}>
          <p className="border-b border-slate-100 px-4 py-3 text-sm font-semibold text-slate-900">Đã xong / đã hủy (7 ngày tới)</p>
          <ul className="divide-y divide-slate-100">
            {done.map((s) => (
              <Row key={s.id} s={s} />
            ))}
          </ul>
        </Card>
      )}
    </div>
  );
};
