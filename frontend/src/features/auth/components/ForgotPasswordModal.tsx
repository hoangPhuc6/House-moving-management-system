import { useState } from 'react';
import { MailCheck } from 'lucide-react';
import { Alert, Button, Field, Input, Modal } from '@/components/ui';
import { authApi } from '@/features/auth/services/authApi';
import { validateEmail } from '@/features/auth/utils';
import { errorMessage } from '@/services/httpClient';

/** Xin liên kết đặt lại mật khẩu. Kết quả luôn giống nhau dù email có tài khoản hay không. */
export const ForgotPasswordModal = ({ initialEmail, onClose }: { initialEmail: string; onClose: () => void }) => {
  const [email, setEmail] = useState(initialEmail);
  const [fieldError, setFieldError] = useState<string>();
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);

  const send = async () => {
    const invalid = validateEmail(email);
    setFieldError(invalid);
    if (invalid || sending) return;
    setSending(true);
    setError(null);
    try {
      await authApi.forgotPassword(email);
      setSent(true);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSending(false);
    }
  };

  return (
    <Modal
      open
      onClose={onClose}
      title="Đặt lại mật khẩu"
      footer={
        sent ? (
          <Button onClick={onClose}>Đã hiểu</Button>
        ) : (
          <>
            <Button variant="secondary" onClick={onClose}>
              Hủy
            </Button>
            <Button disabled={sending} onClick={() => void send()}>
              {sending ? 'Đang gửi…' : 'Gửi liên kết'}
            </Button>
          </>
        )
      }
    >
      {sent ? (
        <div className="flex items-start gap-3">
          <MailCheck className="mt-0.5 size-5 shrink-0 text-emerald-600" />
          <p>
            Nếu <b>{email.trim()}</b> đã đăng ký, liên kết đặt lại mật khẩu sẽ tới hộp thư trong ít phút và có hiệu lực 15 phút. Không thấy thư thì kiểm tra mục Spam.
          </p>
        </div>
      ) : (
        <form
          noValidate
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault();
            void send();
          }}
        >
          <p>Nhập email đã đăng ký, chúng tôi gửi liên kết để bạn đặt mật khẩu mới.</p>
          <Field label="Email" error={fieldError}>
            <Input
              type="email"
              autoComplete="email"
              autoFocus
              placeholder="ban@email.com"
              invalid={Boolean(fieldError)}
              value={email}
              onChange={(e) => {
                setEmail(e.target.value);
                setFieldError(undefined);
              }}
            />
          </Field>
          {error && <Alert tone="danger" title={error} />}
        </form>
      )}
    </Modal>
  );
};
