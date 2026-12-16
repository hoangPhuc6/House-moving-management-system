import { useState } from 'react';
import { RefreshCw, Star } from 'lucide-react';
import { Alert, Button, Card, Field, cx } from '@/components/ui';
import { errorMessage } from '@/services/httpClient';
import { useApiQuery } from '@/hooks/useApiQuery';
import { useApp } from '@/services/store/AppStore';
import { feedbackApi } from '@/features/customer/services/feedbackApi';
import { formatDateTime } from './status';

const RATING_TEXT = ['', 'Rất tệ', 'Chưa hài lòng', 'Bình thường', 'Hài lòng', 'Rất hài lòng'];

const Stars = ({ value, onChange, size = 'size-7' }: { value: number; onChange?: (n: number) => void; size?: string }) => {
  const [hover, setHover] = useState(0);
  const shown = hover || value;
  return (
    <div className="flex gap-1" onMouseLeave={() => setHover(0)} role={onChange ? 'radiogroup' : undefined} aria-label="Điểm đánh giá">
      {[1, 2, 3, 4, 5].map((n) =>
        onChange ? (
          <button
            key={n}
            type="button"
            role="radio"
            aria-checked={value === n}
            aria-label={`${n} sao – ${RATING_TEXT[n]}`}
            onMouseEnter={() => setHover(n)}
            onClick={() => onChange(n)}
            className="rounded-md p-0.5 focus-visible:ring-2 focus-visible:ring-brand focus-visible:outline-none"
          >
            <Star className={cx(size, n <= shown ? 'fill-amber-400 text-amber-400' : 'text-slate-300')} />
          </button>
        ) : (
          <Star key={n} className={cx(size, n <= value ? 'fill-amber-400 text-amber-400' : 'text-slate-300')} />
        ),
      )}
    </div>
  );
};

/** Đánh giá đơn đã hoàn tất (F-05, T-06): mỗi đơn một lần, không sửa được. */
export const FeedbackPanel = ({ bookingId }: { bookingId: number }) => {
  const { dispatch } = useApp();
  const feedback = useApiQuery((s) => feedbackApi.get(bookingId, s), [bookingId]);
  const [rating, setRating] = useState(0);
  const [comment, setComment] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async () => {
    if (rating < 1) {
      setError('Vui lòng chọn số sao');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await feedbackApi.create(bookingId, rating, comment);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Cảm ơn bạn đã đánh giá' });
      feedback.reload();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  if (feedback.error) {
    return (
      <Card>
        <Alert tone="danger" title="Chưa tải được đánh giá" action={<Button size="sm" variant="secondary" icon={RefreshCw} onClick={feedback.reload}>Thử lại</Button>}>
          {errorMessage(feedback.error)}
        </Alert>
      </Card>
    );
  }
  if (feedback.loading && feedback.data === null) return null;
  const f = feedback.data;

  return (
    <Card className="space-y-3">
      <p className="flex items-center gap-2 text-base font-semibold text-slate-900">
        <Star className="size-5 text-brand" /> Đánh giá dịch vụ
      </p>
      {f ? (
        <div className="space-y-2">
          <div className="flex items-center gap-3">
            <Stars value={f.rating} size="size-5" />
            <span className="text-sm font-semibold text-slate-700">{RATING_TEXT[f.rating]}</span>
          </div>
          {f.comment && <p className="whitespace-pre-line text-sm text-slate-700">{f.comment}</p>}
          <p className="text-xs text-slate-400">Đánh giá lúc {formatDateTime(f.createdAt)}</p>
        </div>
      ) : (
        <div className="space-y-3">
          <p className="text-sm text-slate-600">Chuyến chuyển nhà của bạn thế nào? Bạn chỉ đánh giá được một lần.</p>
          <div className="flex items-center gap-3">
            <Stars value={rating} onChange={setRating} />
            {rating > 0 && <span className="text-sm font-semibold text-slate-700">{RATING_TEXT[rating]}</span>}
          </div>
          <Field label="Nhận xét (không bắt buộc)">
            <textarea
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              rows={3}
              maxLength={2000}
              className="w-full rounded-xl border border-slate-200 bg-white p-3 text-sm text-slate-900 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none"
              placeholder="Đội ngũ, thời gian, cách bọc đồ…"
            />
          </Field>
          {error && <Alert tone="danger" title={error} />}
          <div className="flex justify-end">
            <Button onClick={() => void submit()} disabled={saving}>
              {saving ? 'Đang gửi…' : 'Gửi đánh giá'}
            </Button>
          </div>
        </div>
      )}
    </Card>
  );
};
