import { useState } from 'react';
import { CalendarClock, Pencil, Plus, Power } from 'lucide-react';
import { Badge, Button, Card, cx, EmptyState, Field, Input } from '@/components/ui';
import { configApi, type SaveTimeSlotRequest } from '@/features/admin/services/configApi';
import type { SurveyTimeSlot } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { FormModal, Loading, LoadError, thCls, useSave } from './shared';

const SlotForm = ({ slot, onClose, onSaved }: { slot: SurveyTimeSlot | null; onClose: () => void; onSaved: () => void }) => {
  const [v, setV] = useState<SaveTimeSlotRequest>({
    label: slot?.label ?? '',
    startTime: slot?.startTime.slice(0, 5) ?? '',
    endTime: slot?.endTime.slice(0, 5) ?? '',
    isActive: slot?.isActive ?? true,
  });
  const [tried, setTried] = useState(false);
  const { saving, error, run } = useSave();
  const errors = {
    label: v.label.trim() ? null : 'Nhập tên khung giờ',
    start: v.startTime ? null : 'Chọn giờ bắt đầu',
    end: !v.endTime ? 'Chọn giờ kết thúc' : v.endTime > v.startTime ? null : 'Phải sau giờ bắt đầu',
  };
  const submit = async () => {
    setTried(true);
    if (Object.values(errors).some(Boolean)) return;
    const body = { ...v, label: v.label.trim() };
    if (await run(() => (slot ? configApi.updateTimeSlot(slot.id, body) : configApi.createTimeSlot(body)), `Đã lưu khung giờ ${body.label}`)) onSaved();
  };
  return (
    <FormModal title={slot ? 'Sửa khung giờ' : 'Thêm khung giờ'} saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      <Field label="Tên khung giờ" error={tried ? errors.label : null}>
        <Input value={v.label} maxLength={50} placeholder="VD: Trưa" onChange={(e) => setV({ ...v, label: e.target.value })} />
      </Field>
      <div className="grid grid-cols-2 gap-3">
        <Field label="Bắt đầu" error={tried ? errors.start : null}>
          <Input type="time" value={v.startTime} onChange={(e) => setV({ ...v, startTime: e.target.value })} />
        </Field>
        <Field label="Kết thúc" error={tried ? errors.end : null}>
          <Input type="time" value={v.endTime} onChange={(e) => setV({ ...v, endTime: e.target.value })} />
        </Field>
      </div>
    </FormModal>
  );
};

/** Khung giờ khách chọn khi hẹn khảo sát tận nơi hoặc video call. */
export const TimeSlotsTab = () => {
  const list = useApiQuery((s) => configApi.timeSlots(s), []);
  const [form, setForm] = useState<{ slot: SurveyTimeSlot | null } | null>(null);
  const { saving, runToast } = useSave();
  if (list.error) return <LoadError error={list.error} onRetry={list.reload} />;
  if (!list.data) return <Loading />;
  const rows = [...list.data].sort((a, b) => a.startTime.localeCompare(b.startTime));
  return (
    <>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <p className="text-sm text-slate-500">Khách chọn một trong các khung đang dùng khi hẹn khảo sát.</p>
        <Button icon={Plus} onClick={() => setForm({ slot: null })}>
          Thêm khung giờ
        </Button>
      </div>
      <Card padded={false}>
        <div className="overflow-x-auto">
        <table className="w-full min-w-[520px] text-sm">
          <thead>
            <tr className={thCls}>
              <th className="px-6 py-3">Tên</th>
              <th className="px-3 py-3">Giờ</th>
              <th className="px-3 py-3">Trạng thái</th>
              <th className="px-6 py-3 text-right">Thao tác</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {rows.length === 0 && (
              <tr>
                <td colSpan={4} className="p-6">
                  <EmptyState icon={CalendarClock} title="Chưa có khung giờ nào" />
                </td>
              </tr>
            )}
            {rows.map((s) => (
              <tr key={s.id} className={cx(!s.isActive && 'text-slate-400')}>
                <td className="px-6 py-3.5 font-semibold">{s.label}</td>
                <td className="px-3 py-3.5 tabular-nums">
                  {s.startTime.slice(0, 5)} đến {s.endTime.slice(0, 5)}
                </td>
                <td className="px-3 py-3.5">
                  <Badge tone={s.isActive ? 'success' : 'neutral'}>{s.isActive ? 'Đang dùng' : 'Đã ngừng'}</Badge>
                </td>
                <td className="px-6 py-3.5">
                  <div className="flex justify-end gap-1.5">
                    <Button size="sm" variant="secondary" icon={Pencil} onClick={() => setForm({ slot: s })}>
                      Sửa
                    </Button>
                    <Button
                      size="sm"
                      variant="ghost"
                      icon={Power}
                      disabled={saving}
                      onClick={() => void runToast(() => configApi.toggleTimeSlot(s.id), s.isActive ? `Đã ngừng khung ${s.label}` : `Đã dùng lại khung ${s.label}`).then((ok) => ok && list.reload())}
                    >
                      {s.isActive ? 'Ngừng' : 'Dùng lại'}
                    </Button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        </div>
      </Card>
      {form && <SlotForm slot={form.slot} onClose={() => setForm(null)} onSaved={() => { setForm(null); list.reload(); }} />}
    </>
  );
};
