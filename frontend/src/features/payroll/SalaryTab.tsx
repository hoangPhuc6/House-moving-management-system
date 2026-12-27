import { useState } from 'react';
import { Pencil } from 'lucide-react';
import { Badge, Button, Card, Field, Input } from '@/components/ui';
import { FormModal, Loading, LoadError, NumberField, thCls, useSave } from '@/features/admin/config/shared';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { monthLabel } from './PayrollBreakdown';
import { payrollApi, type SaveSalaryConfig, type StaffSalary } from './payrollApi';

/** Mức gợi ý cho nhân viên chưa có mức lương, cùng số khởi tạo ở migration. */
const DEFAULTS: Omit<SaveSalaryConfig, 'effectiveMonth'> = {
  baseSalary: 7_000_000,
  includedTripPay: 1_000_000,
  hourlyRate: 50_000,
  driverTripAllowance: 50_000,
};

/** Điều phối hưởng lương tháng cố định, không đi chuyến. */
const COORDINATOR_DEFAULTS: typeof DEFAULTS = { baseSalary: 8_000_000, includedTripPay: 0, hourlyRate: 0, driverTripAllowance: 0 };

const SalaryForm = ({ staff, month, onClose, onSaved }: { staff: StaffSalary; month: string; onClose: () => void; onSaved: () => void }) => {
  const { saving, error, run } = useSave();
  const monthlyOnly = staff.role === 'COORDINATOR';
  const base = staff.current ?? staff.history[0] ?? (monthlyOnly ? COORDINATOR_DEFAULTS : DEFAULTS);
  const [form, setForm] = useState<SaveSalaryConfig>({
    effectiveMonth: month,
    baseSalary: base.baseSalary,
    includedTripPay: monthlyOnly ? 0 : base.includedTripPay,
    hourlyRate: monthlyOnly ? 0 : base.hourlyRate,
    driverTripAllowance: monthlyOnly ? 0 : base.driverTripAllowance,
  });
  const set = (key: keyof SaveSalaryConfig) => (v: number) => setForm((f) => ({ ...f, [key]: v }));
  const submit = async () => {
    if (await run(() => payrollApi.saveSalary(staff.staffId, form), `Đã lưu mức lương của ${staff.fullName}`)) onSaved();
  };
  return (
    <FormModal title={`Mức lương: ${staff.fullName}`} saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      <Field label="Áp dụng từ tháng" hint="Các tháng trước đó giữ mức cũ.">
        <Input type="month" value={form.effectiveMonth} onChange={(e) => setForm((f) => ({ ...f, effectiveMonth: e.target.value }))} />
      </Field>
      <div className="grid gap-4 sm:grid-cols-2">
        <NumberField
          label="Lương cơ bản / tháng"
          value={form.baseSalary}
          onChange={set('baseSalary')}
          suffix="đ"
          step={100000}
          hint={monthlyOnly ? 'Điều phối hưởng lương tháng, không tính theo chuyến.' : undefined}
        />
        {!monthlyOnly && (
          <>
        <NumberField label="Công đã gồm" value={form.includedTripPay} onChange={set('includedTripPay')} suffix="đ" step={100000} hint="Vượt mức này mới cộng thêm." />
        <NumberField label="Tiền công / giờ" value={form.hourlyRate} onChange={set('hourlyRate')} suffix="đ" step={5000} />
        <NumberField label="Phụ cấp lái xe / chuyến" value={form.driverTripAllowance} onChange={set('driverTripAllowance')} suffix="đ" step={10000} />
          </>
        )}
      </div>
    </FormModal>
  );
};

/** Mức lương đang áp dụng của từng nhân viên. */
export const SalaryTab = ({ month, onChanged }: { month: string; onChanged: () => void }) => {
  const list = useApiQuery((s) => payrollApi.salaries(s), []);
  const [editing, setEditing] = useState<StaffSalary | null>(null);
  if (list.error) return <LoadError error={list.error} onRetry={list.reload} />;
  if (!list.data) return <Loading />;
  return (
    <>
      <Card padded={false}>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[760px] text-sm">
            <thead>
              <tr className={thCls}>
                <th className="px-6 py-3">Nhân viên</th>
                <th className="px-3 py-3 text-right">Lương cơ bản</th>
                <th className="px-3 py-3 text-right">Đã gồm công</th>
                <th className="px-3 py-3 text-right">Công / giờ</th>
                <th className="px-3 py-3 text-right">Lái xe / chuyến</th>
                <th className="px-6 py-3" />
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {list.data.map((st) => (
                <tr key={st.staffId}>
                  <td className="px-6 py-3.5">
                    <p className="font-semibold text-slate-900">{st.fullName}</p>
                    <p className="text-xs text-slate-500">
                      {st.staffCode ?? '—'}
                      {st.role === 'COORDINATOR' && ' • Điều phối'}
                      {st.current && ` • từ ${monthLabel(st.current.effectiveMonth)}`}
                      {!st.active && ' • đã nghỉ việc'}
                    </p>
                  </td>
                  {st.current ? (
                    <>
                      <td className="px-3 py-3.5 text-right font-medium tabular-nums">{formatVND(st.current.baseSalary)}</td>
                      {st.role === 'COORDINATOR' ? (
                        <td colSpan={3} className="px-3 py-3.5 text-right text-slate-500">Lương tháng cố định</td>
                      ) : (
                        <>
                          <td className="px-3 py-3.5 text-right tabular-nums">{formatVND(st.current.includedTripPay)}</td>
                          <td className="px-3 py-3.5 text-right tabular-nums">{formatVND(st.current.hourlyRate)}</td>
                          <td className="px-3 py-3.5 text-right tabular-nums">{formatVND(st.current.driverTripAllowance)}</td>
                        </>
                      )}
                    </>
                  ) : (
                    <td colSpan={4} className="px-3 py-3.5">
                      <Badge tone="warning">Chưa có mức lương</Badge>
                    </td>
                  )}
                  <td className="px-6 py-3.5 text-right">
                    <Button size="sm" variant="secondary" icon={Pencil} onClick={() => setEditing(st)}>
                      Sửa
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
      {editing && <SalaryForm staff={editing} month={month} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); list.reload(); onChanged(); }} />}
    </>
  );
};
