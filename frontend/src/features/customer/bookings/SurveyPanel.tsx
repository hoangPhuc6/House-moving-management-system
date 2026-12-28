import { useRef, useState } from 'react';
import { CalendarClock, Camera, ImageOff, Loader2, Trash2, Upload, Video } from 'lucide-react';
import { Alert, Badge, Button, Card, Field, Input, Modal, Select, cx } from '@/components/ui';
import { SURVEY_METHODS, methodHasAppointment } from '@/features/customer/booking/constants';
import { slotText } from '@/features/customer/booking/StepSurvey';
import { todayISO } from '@/features/customer/booking/useBookingWizard';
import { errorMessage } from '@/services/httpClient';
import type { CustomerSurvey, PhotoCategory, SurveyAttachment, SurveyMethod } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { rescheduleRequestApi } from '@/services/rescheduleRequestApi';
import { useApp } from '@/services/store/AppStore';
import { SURVEY_METHOD_LABEL, SURVEY_STATUS, formatDate } from './status';
import { catalogApi } from '@/features/customer/services/catalogApi';
import { surveyApi } from '@/features/customer/services/surveyApi';

const PHOTO_CATEGORIES: { value: PhotoCategory; label: string }[] = [
  { value: 'ROOMS', label: 'Toàn cảnh phòng' },
  { value: 'BIG', label: 'Đồ lớn (tủ, giường, tủ lạnh…)' },
  { value: 'ACCESS', label: 'Lối đi, cầu thang, thang máy, hẻm' },
  { value: 'PARKING', label: 'Chỗ đỗ xe' },
  { value: 'OTHER', label: 'Khác' },
];

const CATEGORY_LABEL = Object.fromEntries(PHOTO_CATEGORIES.map((c) => [c.value, c.label])) as Record<PhotoCategory, string>;

const ACCEPT = 'image/jpeg,image/png,image/webp,image/heic,video/mp4,video/quicktime';

const AttachmentTile = ({ a, onDelete, deleting }: { a: SurveyAttachment; onDelete?: () => void; deleting: boolean }) => (
  <li className="overflow-hidden rounded-xl border border-slate-200 bg-white">
    <div className="relative aspect-square bg-slate-100">
      {a.accessUrl ? (
        a.fileType === 'VIDEO' ? (
          <video src={a.accessUrl} className="size-full object-cover" controls preload="metadata" />
        ) : (
          <a href={a.accessUrl} target="_blank" rel="noreferrer">
            <img src={a.accessUrl} alt={a.subject ?? 'Ảnh khảo sát'} className="size-full object-cover" loading="lazy" />
          </a>
        )
      ) : (
        <div className="grid size-full place-items-center text-slate-400">
          <ImageOff className="size-6" />
        </div>
      )}
      {a.fileType === 'VIDEO' && (
        <span className="absolute top-1.5 left-1.5 rounded-md bg-slate-900/70 p-1 text-white">
          <Video className="size-3.5" />
        </span>
      )}
    </div>
    <div className="flex items-start justify-between gap-1 p-2">
      <div className="min-w-0 text-[11px] leading-snug">
        <p className="truncate font-semibold text-slate-700">{a.subject || (a.category ? CATEGORY_LABEL[a.category] : 'Ảnh chung')}</p>
        <p className="truncate text-slate-400">{a.source === 'CUSTOMER' ? 'Bạn gửi' : a.uploadedByName || 'Chuyên viên'}</p>
      </div>
      {onDelete && (
        <button type="button" onClick={onDelete} disabled={deleting} className="shrink-0 rounded-md p-1 text-slate-400 hover:bg-rose-50 hover:text-rose-600 disabled:opacity-50" aria-label="Xóa tệp">
          {deleting ? <Loader2 className="size-3.5 animate-spin" /> : <Trash2 className="size-3.5" />}
        </button>
      )}
    </div>
  </li>
);

/** Khách gửi ảnh / video khảo sát (PHOTO, VIDEO_CALL khi còn mở) và xem tệp của lần khảo sát. */
export const Attachments = ({ bookingId, survey, onChanged }: { bookingId: number; survey: CustomerSurvey; onChanged: () => void }) => {
  const { dispatch } = useApp();
  const files = useApiQuery((s) => surveyApi.listAttachments(bookingId, survey.id, s), [bookingId, survey.id]);
  const inputRef = useRef<HTMLInputElement>(null);
  const [category, setCategory] = useState<PhotoCategory>('ROOMS');
  const [subject, setSubject] = useState('');
  const [uploading, setUploading] = useState<{ done: number; total: number } | null>(null);
  const [deletingId, setDeletingId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  const upload = async (list: FileList | null) => {
    if (!list?.length) return;
    const picked = Array.from(list);
    setError(null);
    setUploading({ done: 0, total: picked.length });
    const failed: string[] = [];
    for (const [i, f] of picked.entries()) {
      try {
        await surveyApi.uploadAttachment(bookingId, survey.id, f, { category, subject });
      } catch (e) {
        failed.push(`${f.name}: ${errorMessage(e)}`);
      }
      setUploading({ done: i + 1, total: picked.length });
    }
    setUploading(null);
    if (inputRef.current) inputRef.current.value = '';
    if (failed.length) setError(failed.join(' • '));
    if (failed.length < picked.length) {
      setSubject('');
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã gửi ${picked.length - failed.length} tệp khảo sát` });
    }
    files.reload();
    onChanged();
  };

  const remove = async (id: number) => {
    setDeletingId(id);
    setError(null);
    try {
      await surveyApi.deleteAttachment(bookingId, survey.id, id);
      files.reload();
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setDeletingId(null);
    }
  };

  const list = files.data ?? [];

  return (
    <div className="space-y-3">
      {survey.canUploadPhotos && (
        <div className="space-y-3 rounded-2xl border border-dashed border-slate-300 bg-slate-50/60 p-4">
          <p className="text-sm text-slate-600">
            Chụp toàn cảnh từng phòng, đồ lớn, lối đi / cầu thang và chỗ đỗ xe. Ảnh ≤ 10MB (jpg, png, webp, heic), video ≤ 50MB (mp4, mov); tối đa 50 tệp, trong đó 5 video.
          </p>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Ảnh chụp gì">
              <Select value={category} onChange={(e) => setCategory(e.target.value as PhotoCategory)}>
                {PHOTO_CATEGORIES.map((c) => (
                  <option key={c.value} value={c.value}>
                    {c.label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Mô tả ngắn (tùy chọn)">
              <Input value={subject} maxLength={255} onChange={(e) => setSubject(e.target.value)} placeholder="VD: Thang bộ - điểm đi" />
            </Field>
          </div>
          <input ref={inputRef} type="file" accept={ACCEPT} multiple hidden onChange={(e) => void upload(e.target.files)} />
          <Button icon={uploading ? undefined : Upload} disabled={Boolean(uploading)} onClick={() => inputRef.current?.click()}>
            {uploading ? (
              <>
                <Loader2 className="size-4 animate-spin" /> Đang gửi {uploading.done}/{uploading.total}…
              </>
            ) : (
              'Chọn ảnh / video để gửi'
            )}
          </Button>
        </div>
      )}
      {error && <Alert tone="danger" title="Có tệp chưa gửi / xóa được">{error}</Alert>}
      {files.loading && !files.data ? (
        <p className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải ảnh…
        </p>
      ) : files.error ? (
        <Alert tone="danger" title="Không tải được ảnh khảo sát">{errorMessage(files.error)}</Alert>
      ) : list.length === 0 ? (
        <p className="text-sm text-slate-500">Chưa có ảnh / video nào.</p>
      ) : (
        <ul className="grid grid-cols-3 gap-2 sm:grid-cols-4">
          {list.map((a) => (
            <AttachmentTile
              key={a.id}
              a={a}
              deleting={deletingId === a.id}
              onDelete={survey.canUploadPhotos && a.source === 'CUSTOMER' ? () => void remove(a.id) : undefined}
            />
          ))}
        </ul>
      )}
    </div>
  );
};

/** Khách tự đổi hình thức, ngày và khung giờ khảo sát khi chưa phân người (canChangeMethod). */
export const RescheduleModal = ({ bookingId, survey, maxDate, initialMethod, open, onClose, onDone }: { bookingId: number; survey: CustomerSurvey; maxDate: string; initialMethod?: SurveyMethod; open: boolean; onClose: () => void; onDone: () => void }) => {
  const slots = useApiQuery((s) => catalogApi.surveyTimeSlots(s), [], open);
  const [method, setMethod] = useState<SurveyMethod>(initialMethod ?? survey.surveyMethod);
  const [date, setDate] = useState(survey.surveyDate ?? '');
  const [slotId, setSlotId] = useState<number | null>(null);
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const today = todayISO();
  const appointment = methodHasAppointment(method);

  const save = async () => {
    if (!appointment && method === survey.surveyMethod) {
      onClose();
      return;
    }
    if (appointment && (!date || slotId === null)) {
      setError('Chọn ngày và khung giờ khảo sát');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await rescheduleRequestApi.requestSurvey(bookingId, survey.id, {
        surveyMethod: method,
        surveyDate: appointment ? date : undefined,
        timeSlotId: appointment ? slotId! : undefined,
        reason: reason.trim() || undefined,
      });
      onDone();
      onClose();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Đổi lịch / hình thức khảo sát"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Đóng
          </Button>
          <Button onClick={() => void save()} disabled={saving}>
            {saving ? 'Đang gửi…' : 'Gửi yêu cầu'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <div className="grid gap-2 sm:grid-cols-3" role="radiogroup" aria-label="Hình thức khảo sát">
          {(Object.keys(SURVEY_METHODS) as SurveyMethod[]).map((m) => {
            const meta = SURVEY_METHODS[m];
            const sel = method === m;
            return (
              <button
                key={m}
                type="button"
                role="radio"
                aria-checked={sel}
                onClick={() => {
                  setMethod(m);
                  setError(null);
                }}
                className={cx('flex flex-col items-start gap-1 rounded-xl border p-3 text-left transition-colors', sel ? 'border-brand bg-orange-50/50 ring-1 ring-brand' : 'border-slate-200 hover:border-slate-300')}
              >
                <meta.icon className={cx('size-4', sel ? 'text-brand' : 'text-slate-400')} />
                <span className="text-sm font-semibold text-slate-900">{SURVEY_METHOD_LABEL[m]}</span>
              </button>
            );
          })}
        </div>
        {appointment ? (
          <>
            <Field label="Ngày khảo sát" hint="Trước ngày chuyển nhà">
              <Input type="date" min={today} max={maxDate} value={date} onChange={(e) => setDate(e.target.value)} />
            </Field>
            <div className="grid gap-2 sm:grid-cols-3">
              {(slots.data ?? []).map((s) => (
                <button
                  key={s.id}
                  type="button"
                  aria-pressed={slotId === s.id}
                  onClick={() => setSlotId(s.id)}
                  className={cx(
                    'min-h-11 rounded-xl border px-3 py-2 text-xs font-semibold tabular-nums',
                    slotId === s.id ? 'border-slate-900 bg-slate-900 text-white' : 'border-slate-200 text-slate-700 hover:border-slate-300',
                  )}
                >
                  {slotText(s)}
                </button>
              ))}
            </div>
          </>
        ) : (
          <p className="rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-600">Không cần hẹn lịch. Bạn tải ảnh / video ngay trên trang đơn hàng.</p>
        )}
        <Field label="Lý do" hint="Không bắt buộc">
          <Input value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} placeholder="VD: Buổi sáng tôi bận" />
        </Field>
        <p className="text-xs text-slate-500">Điều phối sẽ xem và duyệt yêu cầu. Lịch hiện tại giữ nguyên tới khi được duyệt.</p>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

/** Thẻ khảo sát ở chi tiết đơn trọn gói: lần khảo sát mới nhất, đổi lịch, gửi / xem ảnh. */
export const SurveyPanel = ({ bookingId, desiredStartAt }: { bookingId: number; desiredStartAt: string }) => {
  const surveys = useApiQuery((s) => surveyApi.list(bookingId, s), [bookingId]);
  const [rescheduling, setRescheduling] = useState(false);
  const latest = surveys.data?.[0];

  // Ngày khảo sát phải trước ngày chuyển
  const moveDate = desiredStartAt.slice(0, 10);
  const d = new Date(`${moveDate}T00:00:00`);
  d.setDate(d.getDate() - 1);
  const maxDate = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

  return (
    <Card className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="flex items-center gap-3">
          <span className="grid size-10 place-items-center rounded-xl bg-orange-50 text-brand ring-1 ring-brand/15">
            <Camera className="size-5" />
          </span>
          <div>
            <p className="text-base font-semibold text-slate-900">Khảo sát</p>
            {latest && <p className="text-sm text-slate-500">{SURVEY_METHOD_LABEL[latest.surveyMethod]} • miễn phí</p>}
          </div>
        </div>
        {latest && <Badge tone={SURVEY_STATUS[latest.status].tone}>{SURVEY_STATUS[latest.status].label}</Badge>}
      </div>

      {surveys.loading && !surveys.data && (
        <p className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải lịch khảo sát…
        </p>
      )}
      {Boolean(surveys.error) && <Alert tone="danger" title="Không tải được lịch khảo sát">{errorMessage(surveys.error)}</Alert>}
      {surveys.data && !latest && <p className="text-sm text-slate-500">Hồ sơ khảo sát đang được tạo, vui lòng tải lại sau ít phút.</p>}

      {latest && (
        <>
          {latest.surveyMethod !== 'PHOTO' && (
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl bg-slate-50 px-4 py-3">
              <div className="flex items-center gap-3 text-sm">
                <CalendarClock className="size-5 text-slate-500" />
                <div>
                  <p className="text-xs text-slate-500">Lịch hẹn</p>
                  <p className="font-semibold text-slate-900">
                    {formatDate(latest.surveyDate)}
                    {latest.timeSlotLabel && ` • ${latest.timeSlotLabel}`}
                  </p>
                  {latest.staffName && <p className="text-xs text-slate-500">Chuyên viên: {latest.staffName}</p>}
                </div>
              </div>
              {latest.canChangeMethod && (
                <Button size="sm" variant="secondary" onClick={() => setRescheduling(true)}>
                  Đổi lịch / hình thức
                </Button>
              )}
            </div>
          )}
          {latest.surveyMethod === 'PHOTO' && latest.canChangeMethod && (
            <button type="button" onClick={() => setRescheduling(true)} className="text-sm font-semibold text-brand hover:underline">
              Khó chụp? Đổi hình thức khảo sát
            </button>
          )}
          {(latest.canUploadPhotos || latest.attachmentCount > 0) && <Attachments bookingId={bookingId} survey={latest} onChanged={surveys.reload} />}
          {latest.canChangeMethod && (
            <RescheduleModal
              key={String(rescheduling)}
              bookingId={bookingId}
              survey={latest}
              maxDate={maxDate}
              open={rescheduling}
              onClose={() => setRescheduling(false)}
              onDone={surveys.reload}
            />
          )}
        </>
      )}
    </Card>
  );
};
