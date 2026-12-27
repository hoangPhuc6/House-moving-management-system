import { useState } from 'react';
import { Alert, Button, Field, Input } from '@/components/ui';
import { MIN_PASSWORD } from '@/features/auth/constants';
import { authApi } from '@/features/auth/services/authApi';
import { validatePassword } from '@/features/auth/utils';
import { errorMessage } from '@/services/httpClient';

const EMPTY = { current: '', next: '', confirm: '' };
type Form = typeof EMPTY;

/** Đổi mật khẩu trong hồ sơ cá nhân (POST /api/users/me/password). */
export const ChangePasswordForm = () => {
  const [open, setOpen] = useState(false);
  const [form, setForm] = useState<Form>(EMPTY);
  const [errors, setErrors] = useState<Partial<Form>>({});
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [done, setDone] = useState(false);

  const set = (k: keyof Form, v: string) => {
    setForm((f) => ({ ...f, [k]: v }));
    setErrors((e) => ({ ...e, [k]: undefined }));
    setError(null);
  };

  const submit = async () => {
    const e: Partial<Form> = {
      current: form.current ? undefined : 'Vui lòng nhập mật khẩu hiện tại',
      next: validatePassword(form.next) ?? (form.next === form.current ? 'Mật khẩu mới phải khác mật khẩu hiện tại' : undefined),
      confirm: form.confirm === form.next ? undefined : 'Mật khẩu nhập lại không khớp',
    };
    setErrors(e);
    if (e.current || e.next || e.confirm || saving) return;
    setSaving(true);
    try {
      await authApi.changePassword(form.current, form.next);
      setForm(EMPTY);
      setOpen(false);
      setDone(true);
    } catch (x) {
      setError(errorMessage(x));
    } finally {
      setSaving(false);
    }
  };

  if (!open) {
    return (
      <div className="space-y-3">
        {done && <Alert tone="success" title="Đã đổi mật khẩu">Các thiết bị khác sẽ phải đăng nhập lại.</Alert>}
        <Button
          variant="secondary"
          size="sm"
          onClick={() => {
            setOpen(true);
            setDone(false);
          }}
        >
          Đổi mật khẩu
        </Button>
      </div>
    );
  }
  return (
    <form
      noValidate
      className="space-y-4"
      onSubmit={(e) => {
        e.preventDefault();
        void submit();
      }}
    >
      <p className="font-semibold text-slate-900">Đổi mật khẩu</p>
      {error && <Alert tone="danger" title={error} />}
      <Field label="Mật khẩu hiện tại" error={errors.current}>
        <Input type="password" autoComplete="current-password" invalid={!!errors.current} value={form.current} onChange={(e) => set('current', e.target.value)} />
      </Field>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="Mật khẩu mới" error={errors.next} hint={`Tối thiểu ${MIN_PASSWORD} ký tự`}>
          <Input type="password" autoComplete="new-password" invalid={!!errors.next} value={form.next} onChange={(e) => set('next', e.target.value)} />
        </Field>
        <Field label="Nhập lại mật khẩu mới" error={errors.confirm}>
          <Input type="password" autoComplete="new-password" invalid={!!errors.confirm} value={form.confirm} onChange={(e) => set('confirm', e.target.value)} />
        </Field>
      </div>
      <div className="flex gap-2">
        <Button type="submit" size="sm" disabled={saving}>
          {saving ? 'Đang đổi…' : 'Lưu mật khẩu mới'}
        </Button>
        <Button
          variant="ghost"
          size="sm"
          onClick={() => {
            setOpen(false);
            setForm(EMPTY);
            setErrors({});
            setError(null);
          }}
        >
          Hủy
        </Button>
      </div>
    </form>
  );
};
