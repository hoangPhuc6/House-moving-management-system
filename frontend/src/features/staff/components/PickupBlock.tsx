import { useState } from 'react';
import { Camera, ClipboardList } from 'lucide-react';
import { Alert, Badge, Button, Field, Input, Modal } from '@/components/ui';
import { PhotoButton, PhotoStrip } from '@/features/order/components/SitePhotoGallery';
import { Block } from '@/features/staff/components/Block';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { liveFieldOf, missingPickup, recordPickup } from '@/services/store/fieldBridge';
import type { EvidencePhoto, Order } from '@/types';

/** Danh sách đồ phải chuyển và tình trạng lúc bốc. Ghi được tới khi xe rời điểm đi. */
export const PickupBlock = ({ order, editable, onEdit }: { order: Order; editable: boolean; onEdit: () => void }) => {
  const items = liveFieldOf(order.id)?.items ?? [];
  if (items.length === 0) return null;
  const missing = missingPickup(order.id).length;
  return (
    <Block
      title="Đồ cần chuyển"
      icon={ClipboardList}
      right={<Badge tone={missing === 0 ? 'success' : 'neutral'}>{missing === 0 ? 'Đã ghi tình trạng' : `Đã ghi ${items.length - missing}/${items.length}`}</Badge>}
    >
      <ul className="divide-y divide-slate-100">
        {items.map((i) => (
          <li key={i.id} className="flex items-start gap-3 py-2 text-sm">
            <span className="min-w-0 flex-1 text-slate-800">
              {i.itemName}
              {i.note && <span className="block text-xs text-slate-500">{i.note}</span>}
              {i.pickupCondition && <span className="block text-xs text-emerald-700">Lúc bốc: {i.pickupCondition}</span>}
            </span>
            {i.isFragile && <Badge tone="warning">Dễ vỡ</Badge>}
            {i.disassemblyRequired && <Badge tone="info">Tháo lắp</Badge>}
            <span className="w-8 shrink-0 text-right font-semibold tabular-nums">×{i.quantity}</span>
          </li>
        ))}
      </ul>
      {editable && (
        <Button variant="secondary" size="lg" block icon={Camera} className="mt-3" onClick={onEdit}>
          {missing === 0 ? 'Sửa tình trạng, thêm ảnh lúc bốc' : 'Ghi tình trạng và chụp ảnh lúc bốc'}
        </Button>
      )}
    </Block>
  );
};

/** Ghi tình trạng từng món trước khi đưa lên xe, kèm ảnh. onSaved chạy sau khi lưu xong. */
export const PickupModal = ({ order, onClose, onSaved }: { order: Order; onClose: () => void; onSaved?: () => void }) => {
  const { dispatch, reload } = useApp();
  const items = liveFieldOf(order.id)?.items ?? [];
  const [conditions, setConditions] = useState<Record<number, string>>(() => Object.fromEntries(items.map((i) => [i.id, i.pickupCondition ?? ''])));
  const [photos, setPhotos] = useState<Record<number, EvidencePhoto[]>>({});
  const [tried, setTried] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const valueOf = (id: number) => (conditions[id] ?? '').trim();
  const missing = items.filter((i) => !valueOf(i.id));

  const save = async () => {
    setTried(true);
    if (missing.length > 0 || busy) return;
    setBusy(true);
    setError(null);
    try {
      const changed = Object.fromEntries(items.filter((i) => valueOf(i.id) !== (i.pickupCondition ?? '').trim()).map((i) => [i.id, valueOf(i.id)]));
      await recordPickup(order.id, changed, photos);
      Object.values(photos).flat().forEach((p) => URL.revokeObjectURL(p.url));
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: 'Đã ghi tình trạng đồ lúc bốc.' });
      await reload?.();
      onClose();
      onSaved?.();
    } catch (e) {
      setError(errorMessage(e));
      void reload?.();
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      size="lg"
      onClose={onClose}
      title="Tình trạng đồ lúc bốc"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy}>
            Hủy
          </Button>
          <Button icon={Camera} onClick={() => void save()} disabled={busy}>
            {busy ? 'Đang lưu…' : onSaved ? 'Lưu và đi tiếp' : 'Lưu'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <p>Kiểm từng món cùng khách trước khi đưa lên xe. Ghi rõ vết trầy, nứt có sẵn và chụp ảnh, để đối chiếu nếu khách khiếu nại.</p>
        {error && <Alert tone="danger" title={error} />}
        <Button
          size="sm"
          variant="soft"
          onClick={() => setConditions((c) => Object.fromEntries(items.map((i) => [i.id, (c[i.id] ?? '').trim() || 'Bình thường, không trầy xước'])))}
        >
          Điền "Bình thường" cho món còn trống
        </Button>
        <ul className="divide-y divide-slate-100">
          {items.map((i) => (
            <li key={i.id} className="space-y-2 py-3">
              <Field label={`${i.itemName} ×${i.quantity}`} error={tried && !valueOf(i.id) ? 'Bắt buộc ghi tình trạng lúc bốc' : null}>
                <div className="flex items-center gap-2">
                  <Input
                    value={conditions[i.id] ?? ''}
                    maxLength={1000}
                    invalid={tried && !valueOf(i.id)}
                    onChange={(e) => setConditions((c) => ({ ...c, [i.id]: e.target.value }))}
                    placeholder="VD: Trầy nhẹ góc trái có sẵn"
                  />
                  <PhotoButton
                    count={photos[i.id]?.length ?? 0}
                    capture
                    label={`Chụp ảnh ${i.itemName}`}
                    onAdd={(added) => setPhotos((p) => ({ ...p, [i.id]: [...(p[i.id] ?? []), ...added] }))}
                  />
                </div>
              </Field>
              <PhotoStrip
                photos={photos[i.id] ?? []}
                onRemove={(id) => {
                  const ph = photos[i.id]?.find((x) => x.id === id);
                  if (ph) URL.revokeObjectURL(ph.url);
                  setPhotos((p) => ({ ...p, [i.id]: (p[i.id] ?? []).filter((x) => x.id !== id) }));
                }}
              />
            </li>
          ))}
        </ul>
      </div>
    </Modal>
  );
};
