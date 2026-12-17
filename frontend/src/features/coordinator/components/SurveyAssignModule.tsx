import { useState } from 'react';
import { AlertTriangle, Camera, ClipboardList, Loader2, RefreshCw, Search, UserCheck } from 'lucide-react';
import { Alert, Badge, Button, Card, EmptyState, Field, Input, Modal, PageHeader, Select, Tabs, cx } from '@/components/ui';
import { SURVEY_METHOD_LABEL, SURVEY_STATUS, formatDate, formatDateTime } from '@/features/customer/bookings/status';
import { managementSurveyApi } from '@/features/coordinator/services/coordinatorApi';
import type { SurveyQueue, SurveyStatus, SurveySummary } from '@/features/coordinator/services/types';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';

type View = 'PENDING' | 'PHOTO_READY' | 'WAITING_PHOTOS' | 'ASSIGNED' | 'SUBMITTED';

const VIEWS: { id: View; label: string; filter: { status?: SurveyStatus; queue?: SurveyQueue } }[] = [
  { id: 'PENDING', label: 'Chờ phân', filter: { status: 'PENDING' } },
  { id: 'PHOTO_READY', label: 'Ảnh đã đủ', filter: { queue: 'PHOTO_READY' } },
  { id: 'WAITING_PHOTOS', label: 'Chờ khách gửi ảnh', filter: { queue: 'WAITING_PHOTOS' } },
  { id: 'ASSIGNED', label: 'Đã phân, chưa nộp', filter: { queue: 'ASSIGNED_NOT_SUBMITTED' } },
  { id: 'SUBMITTED', label: 'Đã khảo sát', filter: { status: 'SUBMITTED' } },
];

export const slotText = (s: SurveySummary) =>
  s.surveyMethod === 'PHOTO' ? 'Khách tự gửi ảnh' : `${formatDate(s.surveyDate)}${s.timeSlot ? ` • ${s.timeSlot.label} ${s.timeSlot.startTime}–${s.timeSlot.endTime}` : ''}`;

/** Chọn người khảo sát; với lịch có ngày + khung giờ thì xem người đó rảnh khung giờ ấy không. */
export const AssignModal = ({ survey, onClose, onDone }: { survey: SurveySummary; onClose: () => void; onDone: () => void }) => {
  const { dispatch } = useApp();
  const movers = useApiQuery((s) => managementSurveyApi.movers(s), []);
  const [staffId, setStaffId] = useState<number | null>(survey.staff?.userId ?? null);
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const dated = survey.surveyDate != null && survey.timeSlot != null;
  const availability = useApiQuery(
    (s) => managementSurveyApi.moverAvailability(staffId!, survey.surveyDate!, s),
    [staffId, survey.surveyDate],
    dated && staffId != null,
  );
  const slot = availability.data?.slots.find((x) => x.slot.id === survey.timeSlot?.id);
  const busy = slot != null && !slot.available && slot.surveyId !== survey.id;

  const submit = async () => {
    if (staffId == null) {
      setError('Chọn người khảo sát');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await managementSurveyApi.assign(survey.id, staffId, note);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã phân người khảo sát đơn ${survey.bookingCode}` });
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
      title={`${survey.staff ? 'Đổi' : 'Phân'} người khảo sát • ${survey.bookingCode}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Hủy
          </Button>
          <Button icon={UserCheck} onClick={() => void submit()} disabled={saving || busy}>
            {saving ? 'Đang lưu…' : 'Phân công'}
          </Button>
        </>
      }
    >
      <div className="space-y-3 text-sm">
        <p className="rounded-xl bg-slate-50 px-3 py-2 text-slate-600">
          {SURVEY_METHOD_LABEL[survey.surveyMethod]} • {slotText(survey)}
          <br />
          {survey.contactName} • {survey.contactPhone} • {survey.pickupAddress}
        </p>
        <Field label="Người khảo sát *">
          {movers.data ? (
            <Select value={staffId ?? ''} onChange={(e) => setStaffId(e.target.value ? Number(e.target.value) : null)}>
              <option value="">— Chọn nhân viên —</option>
              {movers.data.map((m) => (
                <option key={m.userId} value={m.userId}>
                  {m.fullName} ({m.staffCode}){m.photoSurveysHeld > 0 ? ` • đang giữ ${m.photoSurveysHeld} khảo sát ảnh` : ''}
                </option>
              ))}
            </Select>
          ) : (
            <p className="text-slate-500">{movers.error ? errorMessage(movers.error) : 'Đang tải danh sách nhân viên…'}</p>
          )}
        </Field>
        {dated && staffId != null && (
          <div>
            <p className="mb-1.5 text-xs font-semibold text-slate-500">Lịch ngày {formatDate(survey.surveyDate)}</p>
            {availability.data ? (
              <ul className="flex flex-wrap gap-1.5">
                {availability.data.slots.map((x) => (
                  <li key={x.slot.id}>
                    <Badge tone={x.slot.id === survey.timeSlot?.id ? (x.available || x.surveyId === survey.id ? 'success' : 'danger') : x.available ? 'neutral' : 'warning'}>
                      {x.slot.label} {x.slot.startTime}–{x.slot.endTime}: {x.available ? 'rảnh' : x.reason === 'SURVEY' ? (x.surveyId === survey.id ? 'lịch này' : 'đã có khảo sát') : 'đi chuyển nhà'}
                    </Badge>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="flex items-center gap-1.5 text-xs text-slate-500">
                <Loader2 className="size-3.5 animate-spin" /> Đang xem lịch…
              </p>
            )}
            {busy && <Alert tone="danger" className="mt-2" title="Người này đã bận đúng khung giờ của lịch">Chọn người khác, hoặc đổi lịch khảo sát trước.</Alert>}
          </div>
        )}
        <Field label="Ghi chú cho người khảo sát">
          <Input value={note} onChange={(e) => setNote(e.target.value)} maxLength={1000} placeholder="VD: Khách dặn gọi trước 30 phút" />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

/** Điều phối phân người khảo sát (F-08, Q-10): hồ sơ khảo sát tạo tự động khi khách đặt đơn trọn gói. */
export const SurveyAssignModule = () => {
  const [view, setView] = useState<View>('PENDING');
  const [keyword, setKeyword] = useState('');
  const [page, setPage] = useState(0);
  const [assigning, setAssigning] = useState<SurveySummary | null>(null);
  const code = useDebounced(keyword, 350);
  const filter = VIEWS.find((v) => v.id === view)!.filter;
  const list = useApiQuery((s) => managementSurveyApi.list({ ...filter, bookingCode: code, page, size: 15 }, s), [view, code, page]);
  const canAssign = view !== 'SUBMITTED';

  return (
    <>
      <PageHeader
        eyebrow="Khảo sát"
        title="Phân người khảo sát"
        subtitle="Đơn trọn gói mới đặt có sẵn hồ sơ khảo sát theo hình thức khách chọn. Phân người để họ khảo sát và gửi báo giá."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={list.reload} disabled={list.loading}>
            Làm mới
          </Button>
        }
      />
      <Card className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Tabs<View>
            value={view}
            onChange={(v) => {
              setView(v);
              setPage(0);
            }}
            tabs={VIEWS.map((v) => ({ id: v.id, label: v.label }))}
          />
          <div className="relative w-full sm:w-64">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-slate-400" />
            <Input
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value);
                setPage(0);
              }}
              placeholder="Mã đơn, vd BK-2026-0005"
              className="pl-9"
            />
          </div>
        </div>

        {list.error ? (
          <Alert tone="danger" title="Không tải được danh sách">{errorMessage(list.error)}</Alert>
        ) : !list.data ? (
          <p className="flex items-center gap-2 py-10 text-sm text-slate-500">
            <Loader2 className="size-4 animate-spin" /> Đang tải…
          </p>
        ) : list.data.items.length === 0 ? (
          <EmptyState icon={ClipboardList} title="Không có lịch khảo sát nào" />
        ) : (
          <ul className={cx('divide-y divide-slate-100 rounded-xl border border-slate-200', list.loading && 'opacity-60')}>
            {list.data.items.map((s) => (
              <li key={s.id} className="flex flex-wrap items-center gap-3 px-4 py-3 text-sm">
                <div className="min-w-0 flex-1">
                  <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-900">
                    {s.bookingCode}
                    <Badge tone={SURVEY_STATUS[s.status].tone}>{SURVEY_STATUS[s.status].label}</Badge>
                    {s.departureSoon && (
                      <Badge tone="danger" icon={AlertTriangle}>
                        Sắp tới giờ chuyển
                      </Badge>
                    )}
                  </p>
                  <p className="text-xs text-slate-500">
                    {SURVEY_METHOD_LABEL[s.surveyMethod]} • {slotText(s)} • muốn chuyển {formatDateTime(s.desiredStartAt)}
                  </p>
                  <p className="truncate text-xs text-slate-500">
                    {s.contactName} • {s.contactPhone} • {s.pickupAddress}
                  </p>
                </div>
                <div className="flex items-center gap-2 text-xs text-slate-500">
                  <span className="inline-flex items-center gap-1">
                    <Camera className="size-3.5" /> {s.attachmentCount}
                  </span>
                  {s.staff ? <Badge tone="brand">{s.staff.fullName}</Badge> : <Badge tone="warning">Chưa phân</Badge>}
                </div>
                {canAssign && (s.status === 'PENDING' || s.status === 'ASSIGNED') && (
                  <Button size="sm" variant={s.staff ? 'secondary' : 'primary'} icon={UserCheck} onClick={() => setAssigning(s)}>
                    {s.staff ? 'Đổi người' : 'Phân người'}
                  </Button>
                )}
              </li>
            ))}
          </ul>
        )}

        {list.data && list.data.totalPages > 1 && (
          <div className="flex items-center justify-end gap-2 text-sm">
            <span className="text-slate-500">
              Trang {list.data.pageNo}/{list.data.totalPages}
            </span>
            <Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
              Trước
            </Button>
            <Button size="sm" variant="secondary" disabled={list.data.last} onClick={() => setPage((p) => p + 1)}>
              Sau
            </Button>
          </div>
        )}
      </Card>
      {assigning && <AssignModal survey={assigning} onClose={() => setAssigning(null)} onDone={list.reload} />}
    </>
  );
};
