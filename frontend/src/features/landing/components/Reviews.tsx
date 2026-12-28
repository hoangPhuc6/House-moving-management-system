import { StarRating } from '@/components/StarRating';
import { formatDate } from '@/features/customer/bookings/status';
import { landingReviewApi } from '@/features/landing/reviewApi';
import { useApiQuery } from '@/hooks/useApiQuery';

const SHOWN = 6;
/** Lấy dư vì đánh giá chỉ chấm sao, không có lời nhận xét, không đưa vào thẻ. */
const FETCHED = 20;

/** Điểm trung bình và vài đánh giá mới nhất. Chưa có đánh giá hoặc không gọi được backend thì ẩn cả khối. */
export const Reviews = () => {
  const { data } = useApiQuery(async (s) => {
    const [summary, latest] = await Promise.all([landingReviewApi.summary(s), landingReviewApi.latest(FETCHED, s)]);
    return { summary, reviews: latest.items.filter((r) => r.comment?.trim()).slice(0, SHOWN) };
  }, []);
  if (!data || data.summary.total === 0 || data.summary.averageRating == null) return null;
  const { summary, reviews } = data;
  const average = Number(summary.averageRating);

  return (
    <section id="reviews" className="scroll-mt-20 border-t border-slate-200 bg-canvas py-20 sm:py-28">
      <div className="mx-auto max-w-7xl px-4 sm:px-6">
        <div className="grid items-end gap-8 lg:grid-cols-2">
          <div>
            <p className="text-sm font-semibold text-brand">Đánh giá</p>
            <h2 className="mt-2 text-3xl font-bold tracking-tight text-balance sm:text-4xl">Khách nói gì sau chuyến chuyển nhà</h2>
            <div className="mt-6 flex items-center gap-4">
              <p className="text-5xl font-bold tracking-tight tabular-nums">{average.toFixed(1).replace('.', ',')}</p>
              <div>
                <StarRating value={average} className="size-5" />
                <p className="mt-1 text-sm text-slate-500">{summary.total} đánh giá từ đơn đã hoàn tất</p>
              </div>
            </div>
          </div>
          <ul className="space-y-1.5">
            {[5, 4, 3, 2, 1].map((n) => {
              const count = summary.byRating[n] ?? 0;
              return (
                <li key={n} className="flex items-center gap-3 text-sm text-slate-500 tabular-nums">
                  <span className="w-10 shrink-0">{n} sao</span>
                  <span className="h-2 flex-1 overflow-hidden rounded-full bg-slate-200">
                    <span className="block h-full rounded-full bg-amber-400" style={{ width: `${(count / summary.total) * 100}%` }} />
                  </span>
                  <span className="w-8 shrink-0 text-right">{count}</span>
                </li>
              );
            })}
          </ul>
        </div>

        {reviews.length > 0 && (
          <ul className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {reviews.map((r) => (
              <li key={r.id} className="flex flex-col rounded-3xl border border-slate-200 bg-white p-6">
                <StarRating value={r.rating} />
                <p className="mt-4 line-clamp-5 flex-1 text-sm leading-relaxed break-words text-slate-600">{r.comment}</p>
                <p className="mt-5 text-sm font-semibold text-slate-900">
                  {r.customerDisplayName} <span className="font-normal text-slate-400 tabular-nums">· {formatDate(r.createdAt)}</span>
                </p>
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
};
