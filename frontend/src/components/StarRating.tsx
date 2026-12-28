import { Star } from 'lucide-react';
import { cx } from '@/components/ui';

/** Hàng 5 sao chỉ để xem. */
export const StarRating = ({ value, className = 'size-4' }: { value: number; className?: string }) => (
  <div className="flex gap-0.5" role="img" aria-label={`${value} trên 5 sao`}>
    {[1, 2, 3, 4, 5].map((n) => (
      <Star key={n} className={cx(className, n <= Math.round(value) ? 'fill-amber-400 text-amber-400' : 'text-slate-300')} />
    ))}
  </div>
);
