import { useMemo } from 'react';
import { Button } from '@/components/ui';
import type { SurveyAttachment } from '@/features/customer/services/types';
import { SitePhotoGrid } from '@/features/order/components/SitePhotoGallery';
import { SurveyItemList } from '@/features/order/components/SurveyItemList';
import { SURVEY_MEDIA_CATEGORIES } from '@/features/order/surveyStage';
import type { SurveyItem as ApiSurveyItem } from '@/features/staff/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import type { EvidencePhoto, SurveyItem } from '@/types';

/** Đồ đạc và ảnh của một lần khảo sát, đọc từ API theo vai trò đang đăng nhập. */
export interface SurveyFindingsData {
  items: ApiSurveyItem[];
  files: SurveyAttachment[];
}

interface HasStatus {
  id: number;
  status: string;
}
/** Lần khảo sát đang dùng: lần đã nộp mới nhất, chưa nộp thì lần mới nhất chưa hủy. */
export const currentSurveyOf = <T extends HasStatus>(list: T[]): T | null => {
  const sorted = [...list].sort((a, b) => b.id - a.id);
  return sorted.find((s) => s.status === 'SUBMITTED') ?? sorted.find((s) => s.status !== 'CANCELLED') ?? null;
};

const toPhoto = (a: SurveyAttachment): EvidencePhoto => ({
  id: String(a.id),
  name: a.subject || 'Ảnh khảo sát',
  url: a.accessUrl ?? '',
  takenAt: new Date(a.createdAt).getTime(),
  kind: a.fileType === 'VIDEO' ? 'video' : 'image',
});

/** Ảnh / video đã lưu trên hệ thống, nhóm theo món đồ, vị trí hoặc nhóm ảnh. Bấm vào ảnh để xem cỡ lớn. */
export const StoredPhotos = ({ files }: { files: SurveyAttachment[] }) => {
  const viewable = files.filter((f) => f.accessUrl);
  const groups = new Map<string, EvidencePhoto[]>();
  for (const c of SURVEY_MEDIA_CATEGORIES) {
    for (const f of viewable.filter((x) => (x.category ?? 'OTHER') === c.key)) {
      const label = f.subject || c.label;
      groups.set(label, [...(groups.get(label) ?? []), toPhoto(f)]);
    }
  }
  return (
    <div className="space-y-3">
      {[...groups.entries()].map(([label, photos]) => (
        <div key={label}>
          <p className="mb-1.5 text-xs font-semibold text-slate-500">
            {label} <span className="tabular-nums">({photos.length})</span>
          </p>
          <SitePhotoGrid photos={photos} />
        </div>
      ))}
      {viewable.length < files.length && <p className="text-sm text-amber-700">Có {files.length - viewable.length} tệp chưa xem được vì máy chủ chưa kết nối nơi lưu ảnh.</p>}
    </div>
  );
};

const toItem = (i: ApiSurveyItem, files: SurveyAttachment[]): SurveyItem => ({
  name: i.itemName,
  qty: i.quantity,
  fragile: !!i.isFragile,
  disassemble: !!i.disassemblyRequired,
  note: i.note ?? undefined,
  photos: files.filter((f) => f.surveyItemId === i.id && f.accessUrl).map(toPhoto),
});

/** Danh sách đồ, ảnh khách gửi và ảnh người khảo sát chụp. `load` trả null khi đơn chưa có khảo sát. */
export const SurveyFindings = ({ load, loadKey }: { load: (signal: AbortSignal) => Promise<SurveyFindingsData | null>; loadKey: string | number }) => {
  const { data, error, loading, reload } = useApiQuery(load, [loadKey]);
  const view = useMemo(() => {
    if (!data) return null;
    const files = data.files.filter((f) => f.stage === 'SURVEY');
    const itemIds = new Set(data.items.map((i) => i.id));
    return {
      items: data.items.map((i) => toItem(i, files)),
      customer: files.filter((f) => f.source === 'CUSTOMER'),
      surveyor: files.filter((f) => f.source === 'SURVEYOR' && !(f.surveyItemId !== null && f.accessUrl && itemIds.has(f.surveyItemId))),
    };
  }, [data]);

  if (error) {
    return (
      <div className="flex flex-wrap items-center gap-3 text-sm text-slate-600">
        Chưa tải được kết quả khảo sát.
        <Button size="sm" variant="secondary" onClick={reload}>
          Tải lại
        </Button>
      </div>
    );
  }
  if (loading && !view) return <p className="text-sm text-slate-500">Đang tải kết quả khảo sát…</p>;
  if (!view || (view.items.length === 0 && view.customer.length === 0 && view.surveyor.length === 0)) {
    return <p className="text-sm text-slate-500">Chưa có danh sách đồ và ảnh khảo sát.</p>;
  }
  const parts = [
    { title: 'Đồ đạc', body: view.items.length > 0 && <SurveyItemList items={view.items} /> },
    { title: 'Ảnh khách gửi', body: view.customer.length > 0 && <StoredPhotos files={view.customer} /> },
    { title: 'Ảnh người khảo sát chụp', body: view.surveyor.length > 0 && <StoredPhotos files={view.surveyor} /> },
  ].filter((x) => x.body);
  return (
    <div className="space-y-5">
      {parts.map((x) => (
        <section key={x.title}>
          <p className="mb-1.5 text-sm font-semibold text-slate-900">{x.title}</p>
          {x.body}
        </section>
      ))}
    </div>
  );
};
