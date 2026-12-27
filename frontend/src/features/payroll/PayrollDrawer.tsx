import { useState } from 'react';
import { Check, HandCoins, Plus, RotateCcw } from 'lucide-react';
import { Alert, Badge, Button, Drawer, Field, Input, Modal, Select } from '@/components/ui';
import { FormModal, NumberField, useSave } from '@/features/admin/config/shared';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatDateVN, formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { ADJUSTMENT_LABEL, monthLabel, PAYROLL_STATUS, PayrollBreakdown } from './PayrollBreakdown';
import { type AdjustmentType, payrollApi, type PayrollDetail, type PayrollTrip } from './payrollApi';

const LEAVE_LABEL = { LEAVE: 'Nghỉ phép', SICK: 'Nghỉ ốm', OTHER: 'Nghỉ khác' } as const;

type Saved = (task: () => Promise<PayrollDetail>, message: string) => Promise<boolean>;

const TripForm = ({ payrollId, trip, onClose, onSaved }: { payrollId: number; trip: PayrollTrip; onClose: () => void; onSaved: () => void }) => {
  const { saving, error, run } = useSave();
  const [hours, setHours] = useState(trip.hours ?? Number.NaN);
  const [driverAllowance, setDriverAllowance] = useState(trip.driverAllowance);
  const [note, setNote] = useState(trip.note ?? '');
  const submit = async () => {
    if (await run(() => payrollApi.saveTrip(payrollId, trip.id!, { hours, driverAllowance, note }), `Đã sửa giờ công chuyến ${trip.bookingCode}`)) onSaved();
  };
  return (
    <FormModal title={`Sửa giờ công chuyến ${trip.bookingCode}`} saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      <NumberField label="Số giờ tính công" value={hours} onChange={setHours} suffix="giờ" step={0.5} />
      <NumberField label="Phụ cấp lái xe" value={driverAllowance} onChange={setDriverAllowance} suffix="đ" step={1000} />
      <Field label="Lý do" hint="Nhân viên thấy lý do này trong phiếu lương.">
        <Input value={note} maxLength={500} onChange={(e) => setNote(e.target.value)} placeholder="VD: Chạy nửa chuyến, xe hỏng" />
      </Field>
    </FormModal>
  );
};

const AdjustmentForm = ({ detail, onClose, onSaved }: { detail: PayrollDetail; onClose: () => void; onSaved: () => void }) => {
  const { saving, error, run } = useSave();
  const [type, setType] = useState<AdjustmentType>('BONUS');
  const [amount, setAmount] = useState(Number.NaN);
  const [reason, setReason] = useState('');
  const submit = async () => {
    if (await run(() => payrollApi.addAdjustment(detail.summary.id, { type, amount, reason }), `Đã thêm khoản ${ADJUSTMENT_LABEL[type].toLowerCase()}`)) onSaved();
  };
  return (
    <FormModal title="Thêm thưởng / khấu trừ" submitLabel="Thêm" saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      <Field label="Loại">
        <Select value={type} onChange={(e) => setType(e.target.value as AdjustmentType)}>
          {(Object.keys(ADJUSTMENT_LABEL) as AdjustmentType[]).map((k) => (
            <option key={k} value={k}>
              {ADJUSTMENT_LABEL[k]} ({k === 'BONUS' ? 'cộng' : 'trừ'})
            </option>
          ))}
        </Select>
      </Field>
      <NumberField
        label="Số tiền"
        value={amount}
        onChange={setAmount}
        suffix="đ"
        step={1000}
        hint={type === 'DAMAGE' ? `Tổng bồi thường tháng này tối đa ${formatVND(detail.maxDamage)}, phần còn lại trừ vào tháng sau.` : undefined}
      />
      <Field label="Lý do" hint="Nhân viên thấy lý do này trong phiếu lương.">
        <Input value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} />
      </Field>
    </FormModal>
  );
};

const UnpaidDays = ({ detail, busy, save }: { detail: PayrollDetail; busy: boolean; save: Saved }) => {
  const [days, setDays] = useState(detail.summary.unpaidDays);
  return (
    <div className="mb-4 rounded-xl border border-slate-200 p-4">
      <div className="flex items-end gap-3">
        <NumberField label="Ngày nghỉ không lương" value={days} onChange={setDays} suffix="ngày" step={0.5} className="flex-1" />
        <Button
          variant="secondary"
          className="h-11"
          disabled={busy || Number.isNaN(days) || days === detail.summary.unpaidDays}
          onClick={() => void save(() => payrollApi.setUnpaidDays(detail.summary.id, days), 'Đã cập nhật ngày công')}
        >
          Lưu
        </Button>
      </div>
      {detail.leaves.length > 0 && (
        <ul className="mt-3 space-y-1 text-xs text-slate-600">
          {detail.leaves.map((l) => (
            <li key={`${l.fromDate}-${l.toDate}-${l.reason}`}>
              Lịch nghỉ: {LEAVE_LABEL[l.reason]} {formatDateVN(l.fromDate)} – {formatDateVN(l.toDate)}
              {l.note && ` (${l.note})`}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
};

/** Chi tiết bảng lương một nhân viên: xem, sửa khi còn nháp, duyệt, mở lại, ghi nhận đã trả. */
export const PayrollDrawer = ({ payrollId, ended, onClose, onChanged }: { payrollId: number; ended: boolean; onClose: () => void; onChanged: () => void }) => {
  const query = useApiQuery((s) => payrollApi.detail(payrollId, s), [payrollId]);
  const { saving, runToast } = useSave();
  const [trip, setTrip] = useState<PayrollTrip | null>(null);
  const [adding, setAdding] = useState(false);
  const [confirming, setConfirming] = useState<'approve' | 'pay' | null>(null);
  const detail = query.data;
  const s = detail?.summary;
  const draft = s?.status === 'DRAFT';

  const refresh = () => {
    query.reload();
    onChanged();
  };
  const save: Saved = async (task, message) => {
    const ok = await runToast(task, message);
    if (ok) refresh();
    return ok;
  };
  const confirm = async () => {
    const task = confirming === 'approve' ? payrollApi.approve : payrollApi.pay;
    await save(() => task(payrollId), confirming === 'approve' ? 'Đã duyệt bảng lương' : 'Đã ghi nhận trả lương');
    setConfirming(null);
  };

  return (
    <>
      <Drawer
        open
        size="lg"
        onClose={() => !trip && !adding && !confirming && onClose()}
        title={s ? `${s.fullName} (${s.staffCode ?? '—'})` : 'Bảng lương'}
        subtitle={s && `Tháng ${monthLabel(s.month)}`}
        footer={
          s && (
            <>
              {draft && (
                <Button icon={Check} disabled={saving || !ended || s.needsReview} onClick={() => setConfirming('approve')}>
                  Duyệt
                </Button>
              )}
              {s.status === 'APPROVED' && (
                <>
                  <Button icon={HandCoins} variant="success" disabled={saving} onClick={() => setConfirming('pay')}>
                    Đã trả lương
                  </Button>
                  <Button icon={RotateCcw} variant="secondary" disabled={saving} onClick={() => void save(() => payrollApi.reopen(payrollId), 'Đã mở lại bảng lương')}>
                    Mở lại để sửa
                  </Button>
                </>
              )}
            </>
          )
        }
      >
        {Boolean(query.error) && <Alert tone="danger" title={errorMessage(query.error)} />}
        {!detail && query.loading && <p className="text-sm text-slate-500">Đang tải…</p>}
        {detail && s && (
          <>
            <Badge tone={PAYROLL_STATUS[s.status].tone} className="mb-4">{PAYROLL_STATUS[s.status].label}</Badge>
            {draft && !ended && <Alert tone="info" className="mb-4" title="Tháng chưa kết thúc nên chưa duyệt được" />}
            {draft && s.needsReview && <Alert tone="warning" className="mb-4" title="Còn chuyến chưa có giờ công, hãy nhập trước khi duyệt" />}
            {draft && <UnpaidDays key={s.unpaidDays} detail={detail} busy={saving} save={save} />}
            <PayrollBreakdown
              detail={detail}
              busy={saving}
              onEditTrip={draft ? setTrip : undefined}
              onRemove={draft ? (a) => void save(() => payrollApi.removeAdjustment(payrollId, a.id), 'Đã xóa khoản') : undefined}
            />
            {draft && (
              <Button className="mt-3" size="sm" variant="soft" icon={Plus} disabled={saving} onClick={() => setAdding(true)}>
                Thêm thưởng / khấu trừ
              </Button>
            )}
          </>
        )}
      </Drawer>

      {trip && <TripForm payrollId={payrollId} trip={trip} onClose={() => setTrip(null)} onSaved={() => { setTrip(null); refresh(); }} />}
      {adding && detail && <AdjustmentForm detail={detail} onClose={() => setAdding(false)} onSaved={() => { setAdding(false); refresh(); }} />}
      <Modal
        open={confirming !== null}
        onClose={() => !saving && setConfirming(null)}
        title={confirming === 'approve' ? 'Duyệt bảng lương?' : 'Xác nhận đã trả lương?'}
        footer={
          <>
            <Button variant="secondary" disabled={saving} onClick={() => setConfirming(null)}>
              Hủy
            </Button>
            <Button disabled={saving} onClick={() => void confirm()}>
              {saving ? 'Đang lưu…' : confirming === 'approve' ? 'Duyệt' : 'Đã trả'}
            </Button>
          </>
        }
      >
        {s && (confirming === 'approve'
          ? `Khóa số ${formatVND(s.netPay)} cho ${s.fullName}. Nhân viên sẽ xem được phiếu lương này.`
          : `Ghi nhận đã trả ${formatVND(s.netPay)} cho ${s.fullName}. Sau bước này không sửa được nữa.`)}
      </Modal>
    </>
  );
};
