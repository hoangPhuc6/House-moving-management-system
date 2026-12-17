import { useState } from 'react';
import { Package, Pencil, Plus, Trash2, Wrench } from 'lucide-react';
import { Alert, Badge, Button, Field, Input, Modal } from '@/components/ui';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { SurveyItem, SurveyItemRequest } from '@/features/staff/services/types';
import { errorMessage } from '@/services/httpClient';

const empty: SurveyItemRequest = { itemName: '', quantity: 1, isFragile: false, disassemblyRequired: false, note: '' };

const ItemModal = ({ surveyId, item, onClose, onSaved }: { surveyId: number; item: SurveyItem | null; onClose: () => void; onSaved: () => void }) => {
  const [form, setForm] = useState<SurveyItemRequest>(
    item ? { itemName: item.itemName, quantity: item.quantity, isFragile: item.isFragile, disassemblyRequired: item.disassemblyRequired, note: item.note ?? '' } : empty,
  );
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async () => {
    if (!form.itemName.trim()) {
      setError('Nhập tên đồ đạc');
      return;
    }
    if (!Number.isInteger(form.quantity) || form.quantity < 1) {
      setError('Số lượng từ 1 trở lên');
      return;
    }
    const body = { ...form, itemName: form.itemName.trim(), note: form.note?.trim() || undefined };
    setSaving(true);
    setError(null);
    try {
      if (item) await surveyorApi.updateItem(surveyId, item.id, body);
      else await surveyorApi.addItem(surveyId, body);
      onClose();
      onSaved();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      onClose={onClose}
      title={item ? 'Sửa đồ đạc' : 'Thêm đồ đạc'}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Hủy
          </Button>
          <Button onClick={() => void submit()} disabled={saving}>
            {saving ? 'Đang lưu…' : 'Lưu'}
          </Button>
        </>
      }
    >
      <div className="space-y-3 text-sm">
        <div className="grid gap-3 sm:grid-cols-[1fr_120px]">
          <Field label="Tên đồ đạc *">
            <Input value={form.itemName} onChange={(e) => setForm({ ...form, itemName: e.target.value })} maxLength={255} placeholder="VD: Tủ lạnh 2 cánh" autoFocus />
          </Field>
          <Field label="Số lượng *">
            <Input type="number" min={1} value={form.quantity} onChange={(e) => setForm({ ...form, quantity: Number(e.target.value) })} />
          </Field>
        </div>
        <div className="flex flex-wrap gap-4">
          <label className="flex items-center gap-2">
            <input type="checkbox" checked={!!form.isFragile} onChange={(e) => setForm({ ...form, isFragile: e.target.checked })} /> Dễ vỡ
          </label>
          <label className="flex items-center gap-2">
            <input type="checkbox" checked={!!form.disassemblyRequired} onChange={(e) => setForm({ ...form, disassemblyRequired: e.target.checked })} /> Cần tháo lắp
          </label>
        </div>
        <Field label="Ghi chú">
          <Input value={form.note ?? ''} onChange={(e) => setForm({ ...form, note: e.target.value })} maxLength={1000} placeholder="Kích thước, tình trạng, lối đưa ra…" />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

/** Danh sách đồ của lần khảo sát; khóa khi lịch đã nộp / đã hủy. Phải có ít nhất 1 món mới gửi báo giá được. */
export const SurveyItems = ({ surveyId, items, editable, onChanged }: { surveyId: number; items: SurveyItem[]; editable: boolean; onChanged: () => void }) => {
  const [editing, setEditing] = useState<SurveyItem | 'new' | null>(null);
  const [deleting, setDeleting] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  const remove = async (it: SurveyItem) => {
    setDeleting(it.id);
    setError(null);
    try {
      await surveyorApi.deleteItem(surveyId, it.id);
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setDeleting(null);
    }
  };

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2">
        <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
          <Package className="size-4 text-brand" /> Danh sách đồ ({items.length})
        </p>
        {editable && (
          <Button size="sm" variant="secondary" icon={Plus} onClick={() => setEditing('new')}>
            Thêm đồ
          </Button>
        )}
      </div>
      {items.length === 0 ? (
        <p className="rounded-xl border border-dashed border-slate-300 px-3 py-4 text-center text-sm text-slate-500">Chưa có món nào. Cần ít nhất một món để gửi báo giá.</p>
      ) : (
        <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
          {items.map((it) => (
            <li key={it.id} className="flex items-start gap-3 px-3 py-2.5 text-sm">
              <div className="min-w-0 flex-1">
                <p className="flex flex-wrap items-center gap-1.5 font-medium text-slate-900">
                  {it.itemName} <span className="text-slate-500">× {it.quantity}</span>
                  {it.isFragile && <Badge tone="warning">Dễ vỡ</Badge>}
                  {it.disassemblyRequired && (
                    <Badge tone="info" icon={Wrench}>
                      Tháo lắp
                    </Badge>
                  )}
                </p>
                {it.note && <p className="text-xs text-slate-500">{it.note}</p>}
              </div>
              {editable && (
                <div className="flex shrink-0 gap-1">
                  <button type="button" onClick={() => setEditing(it)} className="rounded-md p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700" aria-label={`Sửa ${it.itemName}`}>
                    <Pencil className="size-4" />
                  </button>
                  <button
                    type="button"
                    onClick={() => void remove(it)}
                    disabled={deleting === it.id}
                    className="rounded-md p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600 disabled:opacity-50"
                    aria-label={`Xóa ${it.itemName}`}
                  >
                    <Trash2 className="size-4" />
                  </button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
      {error && <Alert tone="danger" title={error} />}
      {editing && <ItemModal surveyId={surveyId} item={editing === 'new' ? null : editing} onClose={() => setEditing(null)} onSaved={onChanged} />}
    </div>
  );
};
