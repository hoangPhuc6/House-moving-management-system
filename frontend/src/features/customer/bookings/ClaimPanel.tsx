import { useRef, useState } from 'react';
import { FileWarning, ImageOff, Loader2, Paperclip, RefreshCw, Video, X } from 'lucide-react';
import { Alert, Badge, Button, Card, Field, KeyValue, type Tone } from '@/components/ui';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';
import { useApiQuery } from '@/hooks/useApiQuery';
import { useApp } from '@/services/store/AppStore';
import type { Claim, ClaimAttachment, ClaimStatus } from '@/features/customer/services/types';
import { claimApi } from '@/features/customer/services/claimApi';
import { formatDateTime } from './status';

export const CLAIM_STATUS: Record<ClaimStatus, { label: string; tone: Tone }> = {
  OPEN: { label: 'Đã gửi', tone: 'info' },
  INVESTIGATING: { label: 'Đang xem xét', tone: 'brand' },
  PENDING_APPROVAL: { label: 'Chờ duyệt mức đền', tone: 'warning' },
  APPROVED: { label: 'Đã chấp nhận', tone: 'success' },
  REJECTED: { label: 'Không chấp nhận', tone: 'danger' },
};

const MAX_FILES = 10;
const MAX_BYTES = 50 * 1024 * 1024;
const ACCEPT = 'image/jpeg,image/png,image/webp,image/heic,video/mp4,video/quicktime';

/** Lọc tệp theo loại và dung lượng; trả lỗi đầu tiên nếu có tệp bị loại. */
const pickFiles = (list: FileList | null, room: number): { files: File[]; error: string | null } => {
  const all = Array.from(list ?? []);
  const ok = all.filter((f) => (f.type.startsWith('image/') || f.type.startsWith('video/')) && f.size <= MAX_BYTES);
  const files = ok.slice(0, Math.max(0, room));
  if (ok.length < all.length) return { files, error: 'Chỉ nhận ảnh hoặc video, mỗi tệp tối đa 50 MB.' };
  if (files.length < ok.length) return { files, error: `Tối đa ${MAX_FILES} tệp cho mỗi khiếu nại.` };
  return { files, error: null };
};

const FileChips = ({ files, onRemove }: { files: File[]; onRemove: (i: number) => void }) =>
  files.length === 0 ? null : (
    <ul className="flex flex-wrap gap-1.5">
      {files.map((f, i) => (
        <li key={`${f.name}-${i}`} className="inline-flex max-w-full items-center gap-1 rounded-lg bg-slate-100 py-1 pr-1 pl-2 text-xs text-slate-700">
          <span className="truncate">{f.name}</span>
          <button type="button" onClick={() => onRemove(i)} className="rounded p-0.5 text-slate-400 hover:bg-slate-200 hover:text-slate-700" aria-label={`Bỏ ${f.name}`}>
            <X className="size-3.5" />
          </button>
        </li>
      ))}
    </ul>
  );

export const Evidence = ({ a }: { a: ClaimAttachment }) => (
  <li className="relative aspect-square overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
    {a.accessUrl ? (
      a.fileType === 'VIDEO' ? (
        <video src={a.accessUrl} className="size-full object-cover" controls preload="metadata" />
      ) : (
        <a href={a.accessUrl} target="_blank" rel="noreferrer">
          <img src={a.accessUrl} alt="Minh chứng khiếu nại" className="size-full object-cover" loading="lazy" />
        </a>
      )
    ) : (
      <div className="grid size-full place-items-center text-slate-400">
        <ImageOff className="size-5" />
      </div>
    )}
    {a.fileType === 'VIDEO' && (
      <span className="absolute top-1 left-1 rounded bg-slate-900/70 p-0.5 text-white">
        <Video className="size-3" />
      </span>
    )}
  </li>
);

/** Bộ chọn tệp minh chứng (ảnh / video). */
const FilePicker = ({ room, onPick, disabled }: { room: number; onPick: (files: File[], error: string | null) => void; disabled?: boolean }) => {
  const ref = useRef<HTMLInputElement>(null);
  return (
    <>
      <input
        ref={ref}
        type="file"
        accept={ACCEPT}
        multiple
        hidden
        onChange={(e) => {
          const r = pickFiles(e.target.files, room);
          onPick(r.files, r.error);
          e.target.value = '';
        }}
      />
      <Button type="button" variant="secondary" size="sm" icon={Paperclip} onClick={() => ref.current?.click()} disabled={disabled || room <= 0}>
        Thêm ảnh / video
      </Button>
    </>
  );
};

const NewClaimForm = ({ bookingId, deadline, onCreated }: { bookingId: number; deadline: string | null; onCreated: () => void }) => {
  const { dispatch } = useApp();
  const [description, setDescription] = useState('');
  const [files, setFiles] = useState<File[]>([]);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async () => {
    if (!description.trim()) {
      setError('Vui lòng mô tả sự việc');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await claimApi.create(bookingId, description, files);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã gửi khiếu nại' });
      onCreated();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-3">
      <p className="text-sm text-slate-600">
        Đồ đạc bị hư hỏng, thất lạc trong lúc chuyển? Mô tả sự việc và gửi kèm ảnh / video.
        {deadline && <> Hạn khiếu nại: <b className="tabular-nums">{formatDateTime(deadline)}</b>.</>}
      </p>
      <Field label="Mô tả sự việc *">
        <textarea
          value={description}
          onChange={(e) => setDescription(e.target.value)}
          rows={4}
          maxLength={5000}
          className="w-full rounded-xl border border-slate-200 bg-white p-3 text-sm text-slate-900 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none"
          placeholder="VD: Mặt kính tủ trưng bày bị nứt góc trái, phát hiện khi mở bọc lúc 15h"
        />
      </Field>
      <div className="space-y-2">
        <FilePicker
          room={MAX_FILES - files.length}
          disabled={saving}
          onPick={(picked, err) => {
            setFiles((prev) => [...prev, ...picked]);
            setError(err);
          }}
        />
        <FileChips files={files} onRemove={(i) => setFiles((prev) => prev.filter((_, j) => j !== i))} />
      </div>
      {error && <Alert tone="danger" title={error} />}
      <div className="flex justify-end">
        <Button icon={saving ? Loader2 : FileWarning} onClick={() => void submit()} disabled={saving}>
          {saving ? 'Đang gửi…' : 'Gửi khiếu nại'}
        </Button>
      </div>
    </div>
  );
};

const ClaimCard = ({ bookingId, claim, onChanged }: { bookingId: number; claim: Claim; onChanged: () => void }) => {
  const { dispatch } = useApp();
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const status = CLAIM_STATUS[claim.status];
  const canAdd = claim.status === 'OPEN' || claim.status === 'INVESTIGATING';
  const room = MAX_FILES - claim.attachments.length;

  const add = async (files: File[], err: string | null) => {
    setError(err);
    if (files.length === 0) return;
    setUploading(true);
    try {
      await claimApi.addAttachments(bookingId, claim.id, files);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã bổ sung ${files.length} tệp minh chứng` });
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setUploading(false);
    }
  };

  return (
    <li className="space-y-3 rounded-xl border border-slate-200 p-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <p className="text-xs text-slate-500">Gửi {formatDateTime(claim.createdAt)}</p>
        <Badge tone={status.tone}>{status.label}</Badge>
      </div>
      <p className="whitespace-pre-line text-sm text-slate-800">{claim.description}</p>
      {claim.attachments.length > 0 && (
        <ul className="grid grid-cols-4 gap-2 sm:grid-cols-6">
          {claim.attachments.map((a) => (
            <Evidence key={a.id} a={a} />
          ))}
        </ul>
      )}
      {(claim.status === 'APPROVED' || claim.status === 'REJECTED') && (
        <div className="space-y-1 rounded-xl bg-slate-50 px-3 py-2 text-sm">
          {claim.status === 'APPROVED' && claim.agreedAmount != null && <KeyValue label="Mức đền" value={formatVND(claim.agreedAmount)} tone="success" strong />}
          {claim.handlingNote && <p className="whitespace-pre-line text-slate-600">{claim.handlingNote}</p>}
          <p className="text-xs text-slate-400">
            {claim.resolvedAt && <>Xử lý {formatDateTime(claim.resolvedAt)}</>}
            {claim.approvedByName && <> • {claim.approvedByName}</>}
          </p>
        </div>
      )}
      {claim.status === 'APPROVED' && <p className="text-xs text-slate-500">
          {claim.payoutStatus === 'SUCCESS'
            ? `Đã chuyển tiền đền${claim.payoutPaidAt ? ` lúc ${formatDateTime(claim.payoutPaidAt)}` : ''}.`
            : claim.payoutStatus === 'PENDING'
              ? 'Tiền đền đang chờ chuyển. Nhập tài khoản nhận ở mục "Tiền MoveFlow trả bạn" phía trên.'
              : 'Tiền đền MoveFlow chuyển riêng, không trừ vào số tiền thanh toán của đơn.'}
        </p>}
      {canAdd && (
        <div className="flex flex-wrap items-center gap-2">
          <FilePicker room={room} onPick={(f, e) => void add(f, e)} disabled={uploading} />
          {uploading && <Loader2 className="size-4 animate-spin text-slate-400" />}
          <span className="text-xs text-slate-400">
            {claim.attachments.length}/{MAX_FILES} tệp
          </span>
        </div>
      )}
      {error && <Alert tone="danger" title={error} />}
    </li>
  );
};

/** Khiếu nại của đơn trọn gói (F-05, T-05): trong hạn sau khi xác nhận quyết toán, mỗi lúc một khiếu nại chưa xử lý. */
export const ClaimPanel = ({ bookingId }: { bookingId: number }) => {
  const eligibility = useApiQuery((s) => claimApi.eligibility(bookingId, s), [bookingId]);
  const claims = useApiQuery((s) => claimApi.list(bookingId, s), [bookingId]);
  const reload = () => {
    eligibility.reload();
    claims.reload();
  };

  const error = eligibility.error ?? claims.error;
  if (error) {
    return (
      <Card>
        <Alert tone="danger" title="Chưa tải được khiếu nại" action={<Button size="sm" variant="secondary" icon={RefreshCw} onClick={reload}>Thử lại</Button>}>
          {errorMessage(error)}
        </Alert>
      </Card>
    );
  }
  if (!eligibility.data || !claims.data) return null;
  const e = eligibility.data;
  const list = claims.data;
  // Hết hạn và chưa từng khiếu nại: không cần hiện cả mục
  if (!e.canClaim && list.length === 0) {
    return (
      <Card className="flex items-start gap-2 text-sm text-slate-500">
        <FileWarning className="mt-0.5 size-4 shrink-0 text-slate-400" />
        <span>Khiếu nại: {e.reason}</span>
      </Card>
    );
  }

  return (
    <Card className="space-y-4">
      <p className="flex items-center gap-2 text-base font-semibold text-slate-900">
        <FileWarning className="size-5 text-brand" /> Khiếu nại
      </p>
      {list.length > 0 && (
        <ul className="space-y-3">
          {list.map((c) => (
            <ClaimCard key={c.id} bookingId={bookingId} claim={c} onChanged={claims.reload} />
          ))}
        </ul>
      )}
      {e.canClaim ? (
        <NewClaimForm key={list.length} bookingId={bookingId} deadline={e.deadline} onCreated={reload} />
      ) : (
        e.openClaimId == null && e.reason && <p className="text-xs text-slate-500">{e.reason}</p>
      )}
    </Card>
  );
};
