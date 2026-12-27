import { Button } from '@/components/ui';
import { EvidenceTile } from '@/features/admin/components/EvidenceTile';
import { managementSurveyApi } from '@/features/coordinator/services/coordinatorApi';
import { formatDateTime } from '@/features/customer/bookings/status';
import { useApiQuery } from '@/hooks/useApiQuery';

const STAGES = [
  { stage: 'PICKUP', title: 'Lúc bốc', caption: 'Ảnh lúc bốc' },
  { stage: 'DROPOFF', title: 'Lúc giao', caption: 'Ảnh lúc giao' },
] as const;

/** Ảnh đội vận chuyển chụp lúc bốc / lúc giao của một đơn, để đối chiếu với ảnh khách khiếu nại. */
export const CrewEvidence = ({ bookingId }: { bookingId: number }) => (
  <div className="space-y-4">
    <ItemConditions bookingId={bookingId} />
    <CrewPhotos bookingId={bookingId} />
  </div>
);

/** Tình trạng từng món đội ghi lúc bốc và lúc giao. */
const ItemConditions = ({ bookingId }: { bookingId: number }) => {
  const { data } = useApiQuery((s) => managementSurveyApi.findings(bookingId, s), [bookingId]);
  const items = (data?.items ?? []).filter((i) => i.pickupCondition || i.dropoffCondition);
  if (items.length === 0) return null;
  return (
    <ul className="divide-y divide-slate-200 text-sm">
      {items.map((i) => (
        <li key={i.id} className="py-2">
          <p className="font-medium text-slate-900">{i.itemName}</p>
          <p className="text-xs text-slate-600">Lúc bốc: {i.pickupCondition || 'chưa ghi'}</p>
          <p className="text-xs text-slate-600">Lúc giao: {i.dropoffCondition || 'chưa ghi'}</p>
        </li>
      ))}
    </ul>
  );
};

const CrewPhotos = ({ bookingId }: { bookingId: number }) => {
  const { data, error, loading, reload } = useApiQuery((s) => managementSurveyApi.crewPhotos(bookingId, s), [bookingId]);

  if (error) {
    return (
      <div className="space-y-2 text-sm text-slate-600">
        <p>Chưa tải được ảnh của đội.</p>
        <Button variant="secondary" onClick={reload}>
          Tải lại
        </Button>
      </div>
    );
  }
  if (loading || !data) return <p className="text-sm text-slate-500">Đang tải ảnh…</p>;
  if (data.length === 0) return <p className="text-sm text-slate-600">Đội không chụp ảnh nào lúc bốc và lúc giao.</p>;

  return (
    <div className="space-y-3">
      {STAGES.map(({ stage, title, caption }) => {
        const photos = data.filter((a) => a.stage === stage);
        return (
          <div key={stage}>
            <p className="mb-1.5 text-xs font-semibold text-slate-500">{title}</p>
            {photos.length === 0 ? (
              <p className="text-sm text-slate-500">Không có ảnh.</p>
            ) : (
              <div className="grid grid-cols-2 gap-2">
                {photos.map((a) => (
                  <EvidenceTile
                    key={a.id}
                    m={{
                      id: `crew${a.id}`,
                      kind: a.fileType === 'VIDEO' ? 'VIDEO' : 'PHOTO',
                      caption: a.subject || caption,
                      takenAt: formatDateTime(a.createdAt),
                      tone: 'neutral',
                      url: a.accessUrl,
                    }}
                  />
                ))}
              </div>
            )}
          </div>
        );
      })}
    </div>
  );
};
