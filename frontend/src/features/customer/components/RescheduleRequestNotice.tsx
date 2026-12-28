import { useState } from 'react';
import { CalendarClock } from 'lucide-react';
import { Alert, Button } from '@/components/ui';
import { useApiQuery } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { rescheduleRequestApi, wantedLabel, type RescheduleRequest, type RescheduleTarget } from '@/services/rescheduleRequestApi';
import { useApp } from '@/services/store/AppStore';
import { liveRefsOf } from '@/services/store/customerBridge';

/** Yêu cầu đổi lịch mới nhất của đơn theo từng loại; hỏi lại mỗi lần đơn được nạp lại để thấy ngay khi Điều phối xử lý. */
export const useLatestRescheduleRequest = (orderId: string, target: RescheduleTarget) => {
  const { state } = useApp();
  const bookingId = liveRefsOf(orderId)?.bookingId;
  const query = useApiQuery((s) => rescheduleRequestApi.list(bookingId!, s), [bookingId, state.orders], bookingId !== undefined);
  const latest = query.data?.find((r) => r.target === target) ?? null;
  return { latest, pending: latest?.status === 'PENDING', reload: query.reload };
};

/** Cho khách biết yêu cầu đang chờ (rút được) hoặc vừa bị từ chối. Đã duyệt thì lịch mới hiện sẵn trên đơn. */
export const RescheduleRequestNotice = ({ request, onChanged }: { request: RescheduleRequest | null; onChanged: () => void }) => {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  if (!request) return null;

  if (request.status === 'REJECTED') {
    return (
      <Alert tone="warning" icon={CalendarClock} title="Yêu cầu đổi lịch không được duyệt">
        Bạn xin đổi sang {wantedLabel(request)}. Lý do: {request.rejectReason}. Lịch cũ vẫn giữ nguyên, bạn có thể gửi yêu cầu khác.
      </Alert>
    );
  }
  if (request.status !== 'PENDING') return null;

  const withdraw = async () => {
    setBusy(true);
    setError(null);
    try {
      await rescheduleRequestApi.withdraw(request.bookingId, request.id);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
      onChanged();
    }
  };

  return (
    <Alert
      tone="info"
      icon={CalendarClock}
      title="Yêu cầu đổi lịch đang chờ điều phối duyệt"
      action={
        <Button size="sm" variant="secondary" disabled={busy} onClick={() => void withdraw()}>
          Rút yêu cầu
        </Button>
      }
    >
      Bạn xin đổi sang <b>{wantedLabel(request)}</b>. Lịch hiện tại vẫn giữ nguyên tới khi được duyệt.
      {error && <span className="mt-1 block font-medium text-rose-700">{error}</span>}
    </Alert>
  );
};
