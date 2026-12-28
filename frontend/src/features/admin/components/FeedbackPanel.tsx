import { useEffect, useState } from 'react';
import { Eye, EyeOff, Star } from 'lucide-react';
import { Alert, Badge, Button, Card, CardHeader, cx, EmptyState, Select } from '@/components/ui';
import { StarRating } from '@/components/StarRating';
import { useSave } from '@/features/admin/config/shared';
import { dashboardApi } from '@/features/admin/services/dashboardApi';
import type { AdminFeedback, FeedbackStatus } from '@/features/admin/services/types';
import { formatDateTime } from '@/features/customer/bookings/status';
import { useApiQuery } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';

const PAGE_SIZE = 8;

/** Đánh giá của khách, không theo kỳ đang chọn. Đánh giá ẩn không hiện ở trang chủ nhưng vẫn tính vào số liệu. */
export const FeedbackPanel = ({ refreshKey }: { refreshKey: number }) => {
  const [status, setStatus] = useState<FeedbackStatus | ''>('');
  const [rating, setRating] = useState(0);
  const [page, setPage] = useState(0);
  const list = useApiQuery(
    (s) => dashboardApi.feedbacks({ status: status || undefined, rating: rating || undefined, page, size: PAGE_SIZE }, s),
    [status, rating, page, refreshKey],
  );
  const { saving, runToast } = useSave();
  const items = list.data?.items ?? [];
  const totalPages = list.data?.totalPages ?? 0;
  const filtered = !!status || rating > 0;

  // Đang lọc theo trạng thái mà ẩn hết trang cuối thì trang đó không còn: lùi về trang cuối mới.
  useEffect(() => {
    if (list.data && page > 0 && page >= list.data.totalPages) setPage(Math.max(0, list.data.totalPages - 1));
  }, [list.data, page]);

  const toggle = async (f: AdminFeedback) => {
    const hide = f.status === 'VISIBLE';
    const ok = await runToast(
      () => dashboardApi.setFeedbackStatus(f.id, hide ? 'HIDDEN' : 'VISIBLE'),
      hide ? `Đã ẩn đánh giá của đơn #${f.bookingCode}` : `Đã hiện lại đánh giá của đơn #${f.bookingCode}`,
    );
    if (ok) list.reload();
  };

  return (
    <Card padded={false}>
      <div className="p-6 pb-1">
        <CardHeader
          title="Đánh giá của khách"
          icon={Star}
          subtitle="Mới nhất trước, không theo kỳ đang chọn. Đánh giá ẩn không hiện ở trang chủ."
          action={
            <div className="flex gap-2">
              <Select
                className="w-44"
                aria-label="Lọc theo trạng thái"
                value={status}
                onChange={(e) => {
                  setStatus(e.target.value as FeedbackStatus | '');
                  setPage(0);
                }}
              >
                <option value="">Mọi trạng thái</option>
                <option value="VISIBLE">Đang hiện</option>
                <option value="HIDDEN">Đang ẩn</option>
              </Select>
              <Select
                className="w-36"
                aria-label="Lọc theo số sao"
                value={rating}
                onChange={(e) => {
                  setRating(Number(e.target.value));
                  setPage(0);
                }}
              >
                <option value={0}>Mọi số sao</option>
                {[5, 4, 3, 2, 1].map((n) => (
                  <option key={n} value={n}>
                    {n} sao
                  </option>
                ))}
              </Select>
            </div>
          }
        />
      </div>
      {list.error != null && (
        <div className="px-6 pb-6">
          <Alert tone="danger" title="Không tải được đánh giá" action={<Button size="sm" variant="secondary" onClick={list.reload}>Thử lại</Button>}>
            {errorMessage(list.error)}
          </Alert>
        </div>
      )}
      <ul className="divide-y divide-slate-100 border-t border-slate-100">
        {list.data && items.length === 0 && (
          <li className="p-6">
            <EmptyState icon={Star} title={filtered ? 'Không có đánh giá khớp bộ lọc' : 'Chưa có đánh giá'} />
          </li>
        )}
        {items.map((f) => {
          const hidden = f.status === 'HIDDEN';
          return (
            <li key={f.id} className={cx('flex flex-wrap items-start gap-3 px-6 py-3.5 text-sm', hidden && 'bg-slate-50/60')}>
              <StarRating value={f.rating} />
              <div className={cx('min-w-0 flex-1 basis-60', hidden && 'opacity-60')}>
                <p className="font-medium text-slate-800">
                  {f.customerName ?? 'Khách hàng'} <span className="font-normal text-slate-400 tabular-nums">· #{f.bookingCode} · {formatDateTime(f.createdAt)}</span>
                </p>
                <p className="break-words whitespace-pre-line text-slate-500">{f.comment || 'Không có nhận xét'}</p>
              </div>
              <div className="flex items-center gap-2">
                {hidden && <Badge>Đang ẩn</Badge>}
                <Button size="sm" variant="secondary" icon={hidden ? Eye : EyeOff} disabled={saving} onClick={() => void toggle(f)}>
                  {hidden ? 'Hiện lại' : 'Ẩn'}
                </Button>
              </div>
            </li>
          );
        })}
      </ul>
      {totalPages > 1 && (
        <div className="flex items-center justify-between gap-3 border-t border-slate-100 px-6 py-3 text-xs text-slate-500 tabular-nums">
          <span>
            Trang {page + 1} / {totalPages} · {list.data?.totalElements} đánh giá
          </span>
          <div className="flex gap-2">
            <Button size="sm" variant="secondary" disabled={page === 0 || list.loading} onClick={() => setPage((p) => p - 1)}>
              Trước
            </Button>
            <Button size="sm" variant="secondary" disabled={page + 1 >= totalPages || list.loading} onClick={() => setPage((p) => p + 1)}>
              Sau
            </Button>
          </div>
        </div>
      )}
    </Card>
  );
};
