import { useState } from 'react';
import { CalendarOff, Trash2 } from 'lucide-react';
import { Alert, Button, Field, Input, Modal, Select } from '@/components/ui';
import { downtimeApi } from '@/features/coordinator/services/coordinatorApi';
import type { DowntimeReason, DowntimeTarget, ResourceDowntime } from '@/features/coordinator/services/types';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import type { Tone } from '@/components/ui';

export const DOWNTIME_REASON: Record<DowntimeReason, { label: string; tone: Tone }> = {
  MAINTENANCE: { label: 'Bảo dưỡng', tone: 'info' },
  REPAIR: { label: 'Sửa chữa', tone: 'danger' },
  INSPECTION: { label: 'Đăng kiểm', tone: 'info' },
  LEAVE: { label: 'Nghỉ phép', tone: 'warning' },
  SICK: { label: 'Nghỉ ốm', tone: 'warning' },
  OTHER: { label: 'Khác', tone: 'neutral' },
};

const REASONS: Record<DowntimeTarget, DowntimeReason[]> = {
  VEHICLE: ['MAINTENANCE', 'REPAIR', 'INSPECTION', 'OTHER'],
  STAFF: ['LEAVE', 'SICK', 'OTHER'],
};

/** Xe (vehicleId) hoặc nhân viên (users.id) cần ghi lịch nghỉ. */
export interface DowntimeSubject {
  target: DowntimeTarget;
  id: number;
  name: string;
}

export const dateRangeText = (d: Pick<ResourceDowntime, 'fromDate' | 'toDate'>) => {
  const f = (s: string) => s.split('-').reverse().slice(0, 2).join('/');
  return d.fromDate === d.toDate ? f(d.fromDate) : `${f(d.fromDate)} → ${f(d.toDate)}`;
};

/**
 * Ghi lịch nghỉ cho một xe (bảo dưỡng, sửa chữa, đăng kiểm) hoặc nhân viên (nghỉ phép, ốm): bắt buộc từ ngày → đến ngày
 * để xếp xe / khảo sát tự chặn đúng những ngày đó. Có sẵn `existing` thì sửa hoặc xóa lịch đó.
 */
export const DowntimeModal = ({ subject, existing, defaultFrom, onClose, onDone }: { subject: DowntimeSubject; existing?: ResourceDowntime | null; defaultFrom: string; onClose: () => void; onDone: () => void }) => {
  const { dispatch } = useApp();
  const [reason, setReason] = useState<DowntimeReason>(existing?.reason ?? REASONS[subject.target][0]!);
  const [fromDate, setFrom] = useState(existing?.fromDate ?? defaultFrom);
  const [toDate, setTo] = useState(existing?.toDate ?? defaultFrom);
  const [note, setNote] = useState(existing?.note ?? '');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const invalid = !fromDate || !toDate || toDate < fromDate;

  const run = async (fn: () => Promise<unknown>, message: string) => {
    setSaving(true);
    setError(null);
    try {
      await fn();
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
      onDone();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  const save = () => {
    const body = { reason, fromDate, toDate, note: note.trim() || undefined };
    return run(
      () =>
        existing
          ? downtimeApi.update(existing.id, body)
          : downtimeApi.create({ ...body, target: subject.target, ...(subject.target === 'VEHICLE' ? { vehicleId: subject.id } : { staffUserId: subject.id }) }),
      `Đã ghi lịch nghỉ cho ${subject.name}`,
    );
  };

  return (
    <Modal
      open
      onClose={onClose}
      title={`${existing ? 'Sửa' : 'Ghi'} lịch nghỉ · ${subject.name}`}
      footer={
        <>
          {existing && (
            <Button variant="danger" icon={Trash2} className="mr-auto" disabled={saving} onClick={() => void run(() => downtimeApi.remove(existing.id), `Đã xóa lịch nghỉ của ${subject.name}`)}>
              Xóa
            </Button>
          )}
          <Button variant="secondary" onClick={onClose}>
            Hủy
          </Button>
          <Button icon={CalendarOff} onClick={() => void save()} disabled={saving || invalid}>
            {saving ? 'Đang lưu…' : 'Lưu'}
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        <Field label="Lý do">
          <Select value={reason} onChange={(e) => setReason(e.target.value as DowntimeReason)}>
            {REASONS[subject.target].map((r) => (
              <option key={r} value={r}>
                {DOWNTIME_REASON[r].label}
              </option>
            ))}
          </Select>
        </Field>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label="Từ ngày">
            <Input type="date" value={fromDate} onChange={(e) => setFrom(e.target.value)} />
          </Field>
          <Field label="Đến hết ngày" error={toDate && fromDate && toDate < fromDate ? 'Phải từ ngày bắt đầu trở đi' : null}>
            <Input type="date" min={fromDate} value={toDate} onChange={(e) => setTo(e.target.value)} />
          </Field>
        </div>
        <Field label="Ghi chú">
          <Input value={note} onChange={(e) => setNote(e.target.value)} maxLength={1000} placeholder="VD: Thay nhớt, kiểm tra phanh" />
        </Field>
        <p className="text-xs text-slate-500">Backend từ chối nếu khoảng nghỉ trùng chuyến đã xếp cho {subject.target === 'VEHICLE' ? 'xe' : 'người'} này.</p>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};
