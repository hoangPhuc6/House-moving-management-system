import { type ChangeEvent, useState } from 'react';
import { Camera, ClipboardCheck, X } from 'lucide-react';
import { Alert, Button, Field, Input, Modal } from '@/components/ui';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { liveFieldOf, recordDropoff } from '@/services/store/fieldBridge';
import type { Order } from '@/types';

/**
 * Bàn giao (dữ liệu thật): ghi tình trạng sau khi giao cho từng món + ảnh lúc giao, rồi gửi quyết toán cho khách.
 * Đơn trọn gói bắt buộc mọi món có tình trạng lúc giao (backend 8018). Chuyến sang "Đã bàn giao" khi khách xác nhận.
 */
export const HandoverModal = ({ order, onClose }: { order: Order; onClose: () => void }) => {
  const { dispatch } = useApp();
  const live = liveFieldOf(order.id);
  const items = live?.items ?? [];
  const [conditions, setConditions] = useState<Record<number, string>>(() =>
    Object.fromEntries(items.map((i) => [i.id, i.dropoffCondition ?? ''])),
  );
  const [photos, setPhotos] = useState<File[]>([]);
  const [tried, setTried] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const missing = items.filter((i) => !(conditions[i.id] ?? '').trim());
  const fullPackage = live?.serviceMode === 'FULL_PACKAGE';

  const addPhotos = (e: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files ?? []);
    e.target.value = '';
    setPhotos((p) => [...p, ...files]);
  };

  const submit = async () => {
    setTried(true);
    if (fullPackage && missing.length > 0) return;
    setBusy(true);
    setError(null);
    try {
      // Chỉ ghi món có thay đổi so với lần trước.
      const changed = Object.fromEntries(
        items.filter((i) => (conditions[i.id] ?? '').trim() !== (i.dropoffCondition ?? '').trim()).map((i) => [i.id, conditions[i.id] ?? '']),
      );
      await recordDropoff(order.id, changed, photos);
      dispatch({ type: 'ADVANCE_FIELD_STAGE', orderId: order.id, stage: 'HANDED_OVER' });
      onClose();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      size="lg"
      onClose={onClose}
      title="Lập biên bản bàn giao & gửi quyết toán"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy}>
            Hủy
          </Button>
          <Button icon={ClipboardCheck} onClick={() => void submit()} disabled={busy}>
            {busy ? 'Đang gửi…' : 'Gửi quyết toán cho khách'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <p className="text-sm text-slate-600">
          Ghi tình trạng từng món sau khi giao (căn cứ khiếu nại) và chụp ảnh lúc giao. Hệ thống tính tiền quyết toán (giờ làm, phí chờ) và gửi khách xác nhận.
        </p>
        {items.length === 0 ? (
          <p className="rounded-lg bg-slate-50 p-3 text-sm text-slate-500">Chuyến không có danh sách đồ khảo sát.</p>
        ) : (
          <div>
            <div className="mb-2 flex items-center justify-between">
              <p className="text-sm font-medium text-slate-700">Tình trạng lúc giao ({items.length - missing.length}/{items.length})</p>
              <Button
                size="sm"
                variant="soft"
                onClick={() => setConditions((c) => Object.fromEntries(items.map((i) => [i.id, (c[i.id] ?? '').trim() || 'Nguyên vẹn, khách đã kiểm'])))}
              >
                Điền "Nguyên vẹn" cho món còn trống
              </Button>
            </div>
            <ul className="divide-y divide-slate-100">
              {items.map((i) => (
                <li key={i.id} className="py-2.5">
                  <Field
                    label={`${i.itemName} ×${i.quantity}`}
                    hint={i.pickupCondition ? `Lúc bốc: ${i.pickupCondition}` : undefined}
                    error={tried && fullPackage && !(conditions[i.id] ?? '').trim() ? 'Bắt buộc ghi tình trạng lúc giao' : null}
                  >
                    <Input
                      value={conditions[i.id] ?? ''}
                      maxLength={1000}
                      invalid={tried && fullPackage && !(conditions[i.id] ?? '').trim()}
                      onChange={(e) => setConditions((c) => ({ ...c, [i.id]: e.target.value }))}
                      placeholder="VD: Nguyên vẹn / Trầy nhẹ góc trái (có từ lúc bốc)"
                    />
                  </Field>
                </li>
              ))}
            </ul>
          </div>
        )}
        <Field label={`Ảnh lúc giao (${photos.length})`}>
          <div className="flex flex-wrap gap-2">
            {photos.map((f, idx) => (
              <span key={`${f.name}-${idx}`} className="inline-flex items-center gap-1 rounded-lg bg-slate-100 px-2 py-1 text-xs">
                {f.name}
                <button type="button" aria-label={`Bỏ ảnh ${f.name}`} onClick={() => setPhotos((p) => p.filter((_, k) => k !== idx))}>
                  <X className="size-3.5" />
                </button>
              </span>
            ))}
            <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-dashed border-slate-300 px-3 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-50">
              <Camera className="size-4" /> Thêm ảnh
              <input type="file" accept="image/*" capture="environment" multiple className="sr-only" onChange={addPhotos} />
            </label>
          </div>
        </Field>
        {error && <Alert tone="danger">{error}</Alert>}
      </div>
    </Modal>
  );
};
