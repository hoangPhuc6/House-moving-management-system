import { useRef, useState } from 'react';
import { Camera, ImageOff, Loader2, Trash2, Upload, Video } from 'lucide-react';
import { Alert, Button, Field, Input, Select } from '@/components/ui';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { SurveyAttachment } from '@/features/staff/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';

const CATEGORIES = [
  { value: 'ROOMS', label: 'Toàn cảnh phòng' },
  { value: 'BIG', label: 'Đồ lớn' },
  { value: 'ACCESS', label: 'Lối đi, cầu thang, hẻm' },
  { value: 'PARKING', label: 'Chỗ đỗ xe' },
  { value: 'OTHER', label: 'Khác' },
];
const LABEL = Object.fromEntries(CATEGORIES.map((c) => [c.value, c.label])) as Record<string, string>;
const ACCEPT = 'image/jpeg,image/png,image/webp,image/heic,video/mp4,video/quicktime';

const Tile = ({ a, onDelete, deleting }: { a: SurveyAttachment; onDelete?: () => void; deleting: boolean }) => (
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
    <div className="flex items-start justify-between gap-1 p-2 text-[11px] leading-snug">
      <div className="min-w-0">
        <p className="truncate font-semibold text-slate-700">{a.subject || (a.category ? LABEL[a.category] : 'Ảnh chung')}</p>
        <p className="truncate text-slate-400">{a.source === 'CUSTOMER' ? 'Khách gửi' : a.uploadedByName || 'Người khảo sát'}</p>
      </div>
      {onDelete && (
        <button type="button" onClick={onDelete} disabled={deleting} className="shrink-0 rounded-md p-1 text-slate-400 hover:bg-rose-50 hover:text-rose-600 disabled:opacity-50" aria-label="Xóa tệp">
          {deleting ? <Loader2 className="size-3.5 animate-spin" /> : <Trash2 className="size-3.5" />}
        </button>
      )}
    </div>
  </li>
);

/** Ảnh / video của lần khảo sát: xem ảnh khách gửi, người khảo sát tải thêm; khóa khi đã nộp. */
export const SurveyPhotos = ({ surveyId, editable }: { surveyId: number; editable: boolean }) => {
  const files = useApiQuery((s) => surveyorApi.listAttachments(surveyId, s), [surveyId]);
  const inputRef = useRef<HTMLInputElement>(null);
  const [category, setCategory] = useState('ROOMS');
  const [subject, setSubject] = useState('');
  const [uploading, setUploading] = useState<{ done: number; total: number } | null>(null);
  const [deletingId, setDeletingId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  const upload = async (list: FileList | null) => {
    const picked = Array.from(list ?? []);
    if (picked.length === 0) return;
    setError(null);
    setUploading({ done: 0, total: picked.length });
    const failed: string[] = [];
    for (const [i, f] of picked.entries()) {
      try {
        await surveyorApi.uploadAttachment(surveyId, f, { category, subject });
      } catch (e) {
        failed.push(`${f.name}: ${errorMessage(e)}`);
      }
      setUploading({ done: i + 1, total: picked.length });
    }
    setUploading(null);
    if (failed.length) setError(failed.join(' • '));
    files.reload();
  };

  const remove = async (a: SurveyAttachment) => {
    setDeletingId(a.id);
    setError(null);
    try {
      await surveyorApi.deleteAttachment(surveyId, a.id);
      files.reload();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <div className="space-y-3">
      <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
        <Camera className="size-4 text-brand" /> Ảnh / video ({files.data?.length ?? '…'})
      </p>
      {editable && (
        <div className="grid gap-2 sm:grid-cols-[180px_1fr_auto] sm:items-end">
          <Field label="Chụp gì">
            <Select value={category} onChange={(e) => setCategory(e.target.value)}>
              {CATEGORIES.map((c) => (
                <option key={c.value} value={c.value}>
                  {c.label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Mô tả ngắn">
            <Input value={subject} onChange={(e) => setSubject(e.target.value)} maxLength={255} placeholder="VD: Thang bộ điểm đi" />
          </Field>
          <input ref={inputRef} type="file" accept={ACCEPT} multiple hidden onChange={(e) => void upload(e.target.files).finally(() => (e.target.value = ''))} />
          <Button variant="secondary" icon={uploading ? Loader2 : Upload} onClick={() => inputRef.current?.click()} disabled={uploading != null}>
            {uploading ? `Đang tải ${uploading.done}/${uploading.total}` : 'Tải lên'}
          </Button>
        </div>
      )}
      {error && <Alert tone="danger" title={error} />}
      {files.error ? (
        <Alert tone="danger" title="Không tải được ảnh">{errorMessage(files.error)}</Alert>
      ) : files.data && files.data.length === 0 ? (
        <p className="text-sm text-slate-500">Chưa có ảnh nào.</p>
      ) : (
        <ul className="grid grid-cols-3 gap-2 sm:grid-cols-4">
          {files.data?.map((a) => (
            <Tile key={a.id} a={a} deleting={deletingId === a.id} onDelete={editable && a.source !== 'CUSTOMER' ? () => void remove(a) : undefined} />
          ))}
        </ul>
      )}
    </div>
  );
};
