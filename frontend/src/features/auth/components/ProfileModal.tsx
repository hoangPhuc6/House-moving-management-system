import { useEffect, useState } from 'react';
import { Alert, Button, Field, Input, Modal } from '@/components/ui';
import { ChangePasswordForm } from '@/features/auth/components/ChangePasswordForm';
import { PHONE_REGEX } from '@/features/auth/constants';
import { authApi } from '@/features/auth/services/authApi';
import { rememberProfile } from '@/features/auth/session';
import { useApiQuery } from '@/hooks/useApiQuery';
import { ApiError, errorMessage } from '@/services/httpClient';

interface ProfileForm {
  fullName: string;
  phone: string;
  birthday: string;
}
type ProfileErrors = Partial<Record<keyof ProfileForm, string>>;

const EMPTY: ProfileForm = { fullName: '', phone: '', birthday: '' };

/** Tên trường backend → tên ô trên form. */
const FIELD_MAP: Record<string, keyof ProfileForm> = { fullName: 'fullName', phoneNumber: 'phone', birthday: 'birthday' };

/** Xem và sửa hồ sơ của chính mình (GET/PUT /api/users/me). Ngày sinh chỉ khách hàng có. */
export const ProfileModal = ({ open, onClose }: { open: boolean; onClose: () => void }) => {
  const profile = useApiQuery((s) => authApi.me(s), [open], open);
  const [form, setForm] = useState<ProfileForm>(EMPTY);
  const [errors, setErrors] = useState<ProfileErrors>({});
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  const p = profile.data;
  const isCustomer = !!p?.customerCode;

  useEffect(() => {
    if (!p) return;
    setForm({ fullName: p.fullName ?? '', phone: p.phoneNumber ?? '', birthday: p.birthday ?? '' });
    setErrors({});
    setSaveError(null);
    setSaved(false);
  }, [p]);

  const setField = <K extends keyof ProfileForm>(k: K, v: ProfileForm[K]) => {
    setForm((f) => ({ ...f, [k]: v }));
    setErrors((e) => ({ ...e, [k]: undefined }));
    setSaved(false);
  };

  const validate = (): ProfileErrors => {
    const e: ProfileErrors = {};
    if (!form.fullName.trim()) e.fullName = 'Vui lòng nhập họ và tên';
    const phone = form.phone.replace(/\s/g, '');
    if (phone && !PHONE_REGEX.test(phone)) e.phone = 'Số điện thoại không hợp lệ (VD: 0912345678)';
    if (form.birthday && form.birthday >= new Date().toISOString().slice(0, 10)) e.birthday = 'Ngày sinh phải ở quá khứ';
    return Object.fromEntries(Object.entries(e).filter(([, v]) => v)) as ProfileErrors;
  };

  const save = async () => {
    const errs = validate();
    setErrors(errs);
    if (Object.keys(errs).length || saving) return;
    setSaving(true);
    setSaveError(null);
    try {
      const updated = await authApi.updateMe({
        fullName: form.fullName.trim(),
        phoneNumber: form.phone.replace(/\s/g, ''),
        birthday: isCustomer && form.birthday ? form.birthday : null,
      });
      // Cập nhật luôn tên trên header
      if (updated) rememberProfile(updated);
      setSaved(true);
      profile.reload();
    } catch (e) {
      const mapped: ProfileErrors = {};
      if (e instanceof ApiError) {
        Object.entries(e.fieldErrors).forEach(([k, v]) => {
          const key = FIELD_MAP[k];
          if (key) mapped[key] = v;
        });
      }
      if (Object.keys(mapped).length) setErrors(mapped);
      else setSaveError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Hồ sơ cá nhân"
      footer={
        p ? (
          <>
            <Button variant="secondary" onClick={onClose}>
              Đóng
            </Button>
            <Button onClick={() => void save()} disabled={saving}>
              {saving ? 'Đang lưu…' : 'Lưu thay đổi'}
            </Button>
          </>
        ) : undefined
      }
    >
      {profile.loading && !p && <p className="py-6 text-center text-slate-400">Đang tải hồ sơ…</p>}
      {profile.error != null && !p && (
        <Alert tone="danger" title="Không tải được hồ sơ" action={<Button size="sm" variant="secondary" onClick={profile.reload}>Thử lại</Button>}>
          {errorMessage(profile.error)}
        </Alert>
      )}
      {p && (
        <form
          className="space-y-4"
          noValidate
          onSubmit={(e) => {
            e.preventDefault();
            void save();
          }}
        >
          {saved && <Alert tone="success" title="Đã lưu hồ sơ" />}
          {saveError && <Alert tone="danger" title={saveError} />}
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Email">
              <Input value={p.email} disabled />
            </Field>
            <Field label={isCustomer ? 'Mã khách hàng' : 'Mã nhân viên'}>
              <Input value={(isCustomer ? p.customerCode : p.staffCode) ?? '—'} disabled />
            </Field>
          </div>
          <Field label="Họ và tên *" error={errors.fullName}>
            <Input invalid={!!errors.fullName} value={form.fullName} autoComplete="name" onChange={(e) => setField('fullName', e.target.value)} />
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Số điện thoại" error={errors.phone}>
              <Input invalid={!!errors.phone} value={form.phone} inputMode="tel" autoComplete="tel" placeholder="0912345678" onChange={(e) => setField('phone', e.target.value)} />
            </Field>
            {isCustomer && (
              <Field label="Ngày sinh" error={errors.birthday}>
                <Input
                  invalid={!!errors.birthday}
                  type="date"
                  max={new Date().toISOString().slice(0, 10)}
                  value={form.birthday}
                  onChange={(e) => setField('birthday', e.target.value)}
                />
              </Field>
            )}
          </div>
        </form>
      )}
      {p && (
        <div className="mt-5 border-t border-slate-100 pt-5">
          <ChangePasswordForm />
        </div>
      )}
    </Modal>
  );
};
