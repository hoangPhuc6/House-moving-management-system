import { Field, Input, Select } from '@/components/ui';
import type { RefundPayee } from '@/features/customer/services/types';
import { BANKS, payeeErrors } from './refund';

/** Ba ô tài khoản nhận tiền: ngân hàng, số tài khoản, tên chủ tài khoản. */
export const PayeeFields = ({ value, onChange, showErrors }: { value: RefundPayee; onChange: (v: RefundPayee) => void; showErrors: boolean }) => {
  const errors = payeeErrors(value);
  const err = (k: keyof RefundPayee) => (showErrors ? errors[k] : null);
  return (
    <div className="grid gap-3 sm:grid-cols-2">
      <Field label="Ngân hàng" error={err('bank')}>
        <Select value={value.bank} onChange={(e) => onChange({ ...value, bank: e.target.value })}>
          <option value="">Chọn ngân hàng</option>
          {value.bank && !BANKS.includes(value.bank) && <option value={value.bank}>{value.bank}</option>}
          {BANKS.map((b) => (
            <option key={b} value={b}>
              {b}
            </option>
          ))}
        </Select>
      </Field>
      <Field label="Số tài khoản" error={err('accountNumber')}>
        <Input
          value={value.accountNumber}
          invalid={!!err('accountNumber')}
          maxLength={30}
          inputMode="numeric"
          autoComplete="off"
          onChange={(e) => onChange({ ...value, accountNumber: e.target.value.replace(/\s/g, '') })}
        />
      </Field>
      <Field label="Tên chủ tài khoản" error={err('accountName')} className="sm:col-span-2">
        <Input
          value={value.accountName}
          invalid={!!err('accountName')}
          maxLength={255}
          autoComplete="off"
          className="uppercase placeholder:normal-case"
          placeholder="Như trên thẻ hoặc app ngân hàng"
          onChange={(e) => onChange({ ...value, accountName: e.target.value })}
        />
      </Field>
    </div>
  );
};
