import { Timer } from 'lucide-react';
import { Badge } from '@/components/ui';
import { formatCountdown } from '@/services/format';
import { useNow } from '@/services/store/AppStore';

/** Mã 1.1.3 — đếm ngược tới hạn chốt và cọc của báo giá (quá hạn đơn tự hết hạn). */
export const AutoCancelCountdown = ({ deadline, compact }: { deadline: number; compact?: boolean }) => {
  const now = useNow();
  const left = deadline - now;
  if (left <= 0) {
    return (
      <Badge tone="danger" dot pulse>
        {compact ? 'Đã hết hạn' : 'Báo giá đã hết hạn'}
      </Badge>
    );
  }
  return (
    <Badge tone={left < 3 * 60 * 60 * 1000 ? 'danger' : 'warning'} icon={Timer} className="tabular-nums">
      {compact ? formatCountdown(left) : `Còn ${formatCountdown(left)} để đặt cọc`}
    </Badge>
  );
};
