import { useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { CheckCircle2, Eye, EyeOff, Lock } from 'lucide-react';
import { Logo } from '@/components/Logo';
import { Alert, Button, Field, Input } from '@/components/ui';
import { MIN_PASSWORD } from '@/features/auth/constants';
import { authApi } from '@/features/auth/services/authApi';
import { validatePassword } from '@/features/auth/utils';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';

/** Mở từ liên kết trong email: /reset-password#token=... (dùng cho cả quên mật khẩu và đặt mật khẩu lần đầu). */
export const ResetPasswordPage = () => {
  const { hash } = useLocation();
  const token = new URLSearchParams(hash.slice(1)).get('token') ?? '';
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [errors, setErrors] = useState<{ password?: string; confirm?: string }>({});
  const [error, setError] = useState<string | null>(null);
  const [show, setShow] = useState(false);
  const [saving, setSaving] = useState(false);
  const [done, setDone] = useState(false);

  const submit = async () => {
    if (saving) return;
    const next = {
      password: validatePassword(password),
      confirm: !confirm ? 'Vui lòng nhập lại mật khẩu' : confirm !== password ? 'Mật khẩu nhập lại không khớp' : undefined,
    };
    setErrors(next);
    if (next.password || next.confirm) return;
    setSaving(true);
    setError(null);
    try {
      await authApi.resetPassword(token, password);
      setDone(true);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  const type = show ? 'text' : 'password';
  return (
    <div className="grid min-h-screen place-items-center bg-white px-5 py-10">
      <div className="w-full max-w-md">
        <Link to={ROUTES.home} className="mb-8 block w-fit">
          <Logo />
        </Link>
        {done ? (
          <div className="space-y-4">
            <CheckCircle2 className="size-10 text-emerald-600" />
            <h1 className="text-2xl font-bold tracking-tight">Đã đặt mật khẩu mới</h1>
            <p className="text-sm text-slate-500">Các thiết bị đang đăng nhập bằng mật khẩu cũ sẽ phải đăng nhập lại.</p>
            <Link to={ROUTES.login} className="inline-flex h-11 items-center rounded-xl bg-slate-900 px-5 text-sm font-semibold text-white hover:bg-slate-800">
              Đăng nhập
            </Link>
          </div>
        ) : !token ? (
          <div className="space-y-4">
            <h1 className="text-2xl font-bold tracking-tight">Liên kết không đầy đủ</h1>
            <p className="text-sm text-slate-500">Hãy mở lại đúng liên kết trong email, hoặc bấm "Quên mật khẩu?" ở trang đăng nhập để nhận liên kết mới.</p>
            <Link to={ROUTES.login} className="text-sm font-semibold text-brand hover:underline">
              Về trang đăng nhập
            </Link>
          </div>
        ) : (
          <form
            noValidate
            className="space-y-4"
            onSubmit={(e) => {
              e.preventDefault();
              void submit();
            }}
          >
            <div>
              <h1 className="text-2xl font-bold tracking-tight">Đặt mật khẩu mới</h1>
              <p className="mt-1 text-sm text-slate-500">Dùng mật khẩu này để đăng nhập MoveFlow từ lần sau.</p>
            </div>
            {error && (
              <Alert tone="danger" title={error}>
                <Link to={ROUTES.login} className="font-semibold underline">
                  Về trang đăng nhập để xin liên kết mới
                </Link>
              </Alert>
            )}
            <Field label="Mật khẩu mới" error={errors.password} hint={`Tối thiểu ${MIN_PASSWORD} ký tự`}>
              <div className="relative">
                <Lock className="absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-slate-400" />
                <Input className="pr-10 pl-10" type={type} autoComplete="new-password" autoFocus invalid={Boolean(errors.password)} value={password} onChange={(e) => setPassword(e.target.value)} />
                <button type="button" onClick={() => setShow((v) => !v)} className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-400 hover:text-slate-700" aria-label={show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}>
                  {show ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
                </button>
              </div>
            </Field>
            <Field label="Nhập lại mật khẩu" error={errors.confirm}>
              <div className="relative">
                <Lock className="absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-slate-400" />
                <Input className="pl-10" type={type} autoComplete="new-password" invalid={Boolean(errors.confirm)} value={confirm} onChange={(e) => setConfirm(e.target.value)} />
              </div>
            </Field>
            <Button type="submit" size="lg" block disabled={saving}>
              {saving ? 'Đang lưu…' : 'Lưu mật khẩu'}
            </Button>
          </form>
        )}
      </div>
    </div>
  );
};
