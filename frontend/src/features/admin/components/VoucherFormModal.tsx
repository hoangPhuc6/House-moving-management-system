import { useEffect, useState } from 'react';
import { Lock } from 'lucide-react';
import { Alert, Button, Field, Input, Modal, Select, cx } from '@/components/ui';
import { VOUCHER_CODE_REGEX, normalizeVoucherCode } from '@/features/customer/booking/voucher';
import type { DiscountType, SaveVoucherRequest, ServiceMode, VoucherResponse } from '@/features/admin/services/types';
import { voucherApi } from '@/features/admin/services/voucherApi';
import { ApiError, errorMessage } from '@/services/httpClient';

/** Dữ liệu ô nhập: số để dạng chuỗi để ô trống = không đặt. */
interface FormState {
  code: string;
  name: string;
  description: string;
  discountType: DiscountType;
  discountValue: string;
  maxDiscountAmount: string;
  minOrderValue: string;
  serviceMode: ServiceMode | '';
  startsAt: string;
  endsAt: string;
  usageLimitTotal: string;
  usageLimitPerCustomer: string;
}

type FormErrors = Partial<Record<keyof FormState, string>>;

/** Trường không sửa được khi voucher đã có lượt dùng (giống VoucherAdminServiceImpl.lockedFieldsChanged). */
const LOCKED_FIELDS: (keyof FormState)[] = ['code', 'discountType', 'discountValue', 'maxDiscountAmount', 'minOrderValue', 'serviceMode', 'startsAt'];

const pad = (n: number) => String(n).padStart(2, '0');
/** Date → "yyyy-MM-ddTHH:mm" cho ô datetime-local. */
const toLocalInput = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;

const emptyForm = (): FormState => {
  const start = new Date();
  start.setMinutes(0, 0, 0);
  start.setHours(start.getHours() + 1);
  const end = new Date(start);
  end.setDate(end.getDate() + 30);
  return {
    code: '',
    name: '',
    description: '',
    discountType: 'PERCENTAGE',
    discountValue: '',
    maxDiscountAmount: '',
    minOrderValue: '',
    serviceMode: '',
    startsAt: toLocalInput(start),
    endsAt: toLocalInput(end),
    usageLimitTotal: '',
    usageLimitPerCustomer: '1',
  };
};

const str = (n: number | null | undefined) => (n == null ? '' : String(n));

const fromVoucher = (v: VoucherResponse): FormState => ({
  code: v.code,
  name: v.name,
  description: v.description ?? '',
  discountType: v.discountType,
  discountValue: str(v.discountValue),
  maxDiscountAmount: str(v.maxDiscountAmount),
  minOrderValue: v.minOrderValue ? String(v.minOrderValue) : '',
  serviceMode: v.serviceMode ?? '',
  startsAt: v.startsAt.slice(0, 16),
  endsAt: v.endsAt.slice(0, 16),
  usageLimitTotal: str(v.usageLimitTotal),
  usageLimitPerCustomer: str(v.usageLimitPerCustomer),
});

const num = (s: string): number | undefined => (s.trim() === '' ? undefined : Number(s));
const isMoney = (n: number | undefined) => n === undefined || (Number.isFinite(n) && n >= 0 && Math.round(n * 100) === n * 100);
const isPositiveInt = (n: number | undefined) => n === undefined || (Number.isInteger(n) && n >= 1);

const validate = (f: FormState, usedCount: number): FormErrors => {
  const e: FormErrors = {};
  const code = normalizeVoucherCode(f.code);
  if (!code) e.code = 'Nhập mã voucher';
  else if (!VOUCHER_CODE_REGEX.test(code)) e.code = 'Mã dài 3–30 ký tự, chỉ gồm chữ, số, "-" và "_"';
  if (!f.name.trim()) e.name = 'Nhập tên chương trình';
  else if (f.name.trim().length > 255) e.name = 'Tên tối đa 255 ký tự';

  const value = num(f.discountValue);
  if (value === undefined) e.discountValue = 'Nhập mức giảm';
  else if (!isMoney(value) || value <= 0) e.discountValue = 'Mức giảm phải lớn hơn 0';
  else if (f.discountType === 'PERCENTAGE' && (value < 1 || value > 100)) e.discountValue = 'Giảm theo phần trăm phải từ 1 đến 100';

  const cap = num(f.maxDiscountAmount);
  if (f.discountType === 'PERCENTAGE' && cap !== undefined && (!isMoney(cap) || cap <= 0)) e.maxDiscountAmount = 'Trần giảm phải lớn hơn 0';
  const min = num(f.minOrderValue);
  if (!isMoney(min)) e.minOrderValue = 'Giá trị đơn tối thiểu không được âm';

  if (!f.startsAt) e.startsAt = 'Chọn ngày bắt đầu';
  if (!f.endsAt) e.endsAt = 'Chọn ngày kết thúc';
  else if (f.startsAt && f.endsAt <= f.startsAt) e.endsAt = 'Ngày kết thúc phải sau ngày bắt đầu';

  const total = num(f.usageLimitTotal);
  const perCustomer = num(f.usageLimitPerCustomer);
  if (!isPositiveInt(perCustomer)) e.usageLimitPerCustomer = 'Số nguyên từ 1 trở lên';
  if (!isPositiveInt(total)) e.usageLimitTotal = 'Số nguyên từ 1 trở lên, để trống = không giới hạn';
  else if (total !== undefined && total < (perCustomer ?? 1)) e.usageLimitTotal = 'Không được nhỏ hơn giới hạn lượt mỗi khách';
  else if (total !== undefined && total < usedCount) e.usageLimitTotal = `Không được nhỏ hơn số lượt đã dùng (${usedCount})`;
  return e;
};

const toRequest = (f: FormState): SaveVoucherRequest => {
  const percent = f.discountType === 'PERCENTAGE';
  return {
    code: normalizeVoucherCode(f.code),
    name: f.name.trim(),
    description: f.description.trim() || undefined,
    discountType: f.discountType,
    discountValue: Number(f.discountValue),
    maxDiscountAmount: percent ? num(f.maxDiscountAmount) : undefined,
    minOrderValue: num(f.minOrderValue),
    serviceMode: f.serviceMode || undefined,
    startsAt: `${f.startsAt}:00`,
    endsAt: `${f.endsAt}:00`,
    usageLimitTotal: num(f.usageLimitTotal),
    usageLimitPerCustomer: num(f.usageLimitPerCustomer),
  };
};

/** Tạo hoặc sửa voucher. `voucher` null = tạo mới. */
export const VoucherFormModal = ({
  open,
  voucher,
  onClose,
  onSaved,
}: {
  open: boolean;
  voucher: VoucherResponse | null;
  onClose: () => void;
  onSaved: (v: VoucherResponse, created: boolean) => void;
}) => {
  const [form, setForm] = useState<FormState>(emptyForm);
  const [touched, setTouched] = useState(false);
  const [saving, setSaving] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [serverFieldErrors, setServerFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    if (!open) return;
    setForm(voucher ? fromVoucher(voucher) : emptyForm());
    setTouched(false);
    setServerError(null);
    setServerFieldErrors({});
  }, [open, voucher]);

  const locked = Boolean(voucher?.locked);
  const usedCount = voucher?.usedCount ?? 0;
  const errors = touched ? validate(form, usedCount) : {};
  const errorOf = (k: keyof FormState) => errors[k] ?? serverFieldErrors[k] ?? null;
  const isLocked = (k: keyof FormState) => locked && LOCKED_FIELDS.includes(k);
  const percent = form.discountType === 'PERCENTAGE';

  const set = <K extends keyof FormState>(k: K, v: FormState[K]) => {
    setForm((f) => ({ ...f, [k]: v }));
    if (serverFieldErrors[k]) setServerFieldErrors((e) => ({ ...e, [k]: '' }));
  };

  const save = async () => {
    setTouched(true);
    if (Object.keys(validate(form, usedCount)).length > 0 || saving) return;
    setSaving(true);
    setServerError(null);
    setServerFieldErrors({});
    try {
      const body = toRequest(form);
      const saved = voucher ? await voucherApi.update(voucher.id, body) : await voucherApi.create(body);
      onSaved(saved, !voucher);
    } catch (e) {
      setServerError(errorMessage(e));
      if (e instanceof ApiError) setServerFieldErrors(e.fieldErrors);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={() => !saving && onClose()}
      size="lg"
      title={voucher ? `Sửa voucher ${voucher.code}` : 'Tạo voucher mới'}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Hủy
          </Button>
          <Button onClick={() => void save()} disabled={saving}>
            {saving ? 'Đang lưu…' : voucher ? 'Lưu thay đổi' : 'Tạo voucher'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        {locked && (
          <Alert tone="info" icon={Lock} title={`Voucher đã có ${usedCount} lượt dùng`}>
            Chỉ sửa được tên, mô tả, ngày kết thúc và giới hạn lượt. Muốn đổi mức giảm hoặc điều kiện, hãy tắt voucher này và tạo voucher mới.
          </Alert>
        )}
        {serverError && <Alert tone="danger" title={serverError} />}

        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Mã voucher *" error={errorOf('code')} hint="In hoa, 3–30 ký tự: chữ, số, - và _">
            <Input
              value={form.code}
              onChange={(e) => set('code', e.target.value.toUpperCase())}
              disabled={isLocked('code')}
              invalid={Boolean(errorOf('code'))}
              maxLength={30}
              placeholder="CHAOHE2026"
              className="font-mono uppercase"
            />
          </Field>
          <Field label="Tên chương trình *" error={errorOf('name')}>
            <Input value={form.name} onChange={(e) => set('name', e.target.value)} invalid={Boolean(errorOf('name'))} maxLength={255} placeholder="Chào hè 2026" />
          </Field>
          <Field label="Mô tả" className="sm:col-span-2" hint="Hiện cho khách khi nhập mã">
            <textarea
              value={form.description}
              onChange={(e) => set('description', e.target.value)}
              rows={2}
              className="w-full rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none"
              placeholder="Giảm 10% cho đơn chuyển nhà trong tháng 6"
            />
          </Field>
        </div>

        <fieldset className="grid gap-4 rounded-xl border border-slate-200 p-4 sm:grid-cols-3">
          <legend className="px-1 text-xs font-semibold uppercase tracking-wider text-slate-400">Mức giảm</legend>
          <Field label="Kiểu giảm *">
            <Select value={form.discountType} onChange={(e) => set('discountType', e.target.value as DiscountType)} disabled={isLocked('discountType')}>
              <option value="PERCENTAGE">Theo phần trăm</option>
              <option value="FIXED_AMOUNT">Số tiền cố định</option>
            </Select>
          </Field>
          <Field label={percent ? 'Phần trăm giảm *' : 'Số tiền giảm (đ) *'} error={errorOf('discountValue')} hint={percent ? 'Từ 1 đến 100' : undefined}>
            <Input
              type="number"
              min={0}
              step={percent ? 1 : 1000}
              value={form.discountValue}
              onChange={(e) => set('discountValue', e.target.value)}
              disabled={isLocked('discountValue')}
              invalid={Boolean(errorOf('discountValue'))}
            />
          </Field>
          <Field label="Giảm tối đa (đ)" error={errorOf('maxDiscountAmount')} hint={percent ? 'Để trống = không giới hạn' : 'Chỉ dùng khi giảm theo phần trăm'}>
            <Input
              type="number"
              min={0}
              step={1000}
              value={percent ? form.maxDiscountAmount : ''}
              onChange={(e) => set('maxDiscountAmount', e.target.value)}
              disabled={!percent || isLocked('maxDiscountAmount')}
              invalid={Boolean(errorOf('maxDiscountAmount'))}
            />
          </Field>
        </fieldset>

        <fieldset className="grid gap-4 rounded-xl border border-slate-200 p-4 sm:grid-cols-2">
          <legend className="px-1 text-xs font-semibold uppercase tracking-wider text-slate-400">Điều kiện áp dụng</legend>
          <Field label="Gói áp dụng">
            <Select value={form.serviceMode} onChange={(e) => set('serviceMode', e.target.value as ServiceMode | '')} disabled={isLocked('serviceMode')}>
              <option value="">Cả hai gói</option>
              <option value="FULL_PACKAGE">Chỉ trọn gói</option>
              <option value="TRUCK_ONLY">Chỉ thuê xe</option>
            </Select>
          </Field>
          <Field label="Giá trị đơn tối thiểu (đ)" error={errorOf('minOrderValue')} hint="Tính trên tổng trước giảm. Để trống = 0">
            <Input
              type="number"
              min={0}
              step={1000}
              value={form.minOrderValue}
              onChange={(e) => set('minOrderValue', e.target.value)}
              disabled={isLocked('minOrderValue')}
              invalid={Boolean(errorOf('minOrderValue'))}
            />
          </Field>
          <Field label="Bắt đầu *" error={errorOf('startsAt')}>
            <Input type="datetime-local" value={form.startsAt} onChange={(e) => set('startsAt', e.target.value)} disabled={isLocked('startsAt')} invalid={Boolean(errorOf('startsAt'))} />
          </Field>
          <Field label="Kết thúc *" error={errorOf('endsAt')}>
            <Input type="datetime-local" value={form.endsAt} onChange={(e) => set('endsAt', e.target.value)} invalid={Boolean(errorOf('endsAt'))} />
          </Field>
        </fieldset>

        <fieldset className={cx('grid gap-4 rounded-xl border border-slate-200 p-4 sm:grid-cols-2')}>
          <legend className="px-1 text-xs font-semibold uppercase tracking-wider text-slate-400">Giới hạn lượt</legend>
          <Field label="Tổng số lượt" error={errorOf('usageLimitTotal')} hint={usedCount > 0 ? `Đã dùng ${usedCount} lượt. Để trống = không giới hạn` : 'Để trống = không giới hạn'}>
            <Input type="number" min={1} step={1} value={form.usageLimitTotal} onChange={(e) => set('usageLimitTotal', e.target.value)} invalid={Boolean(errorOf('usageLimitTotal'))} />
          </Field>
          <Field label="Số lượt mỗi khách" error={errorOf('usageLimitPerCustomer')} hint="Để trống = 1">
            <Input type="number" min={1} step={1} value={form.usageLimitPerCustomer} onChange={(e) => set('usageLimitPerCustomer', e.target.value)} invalid={Boolean(errorOf('usageLimitPerCustomer'))} />
          </Field>
        </fieldset>
      </div>
    </Modal>
  );
};
