import { type ReactNode, useState } from 'react';
import { Loader2 } from 'lucide-react';
import { Alert, Button, Card, Field, Input, Modal } from '@/components/ui';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';

/** Chạy một thao tác lưu: khóa nút, báo thành công bằng toast, giữ câu lỗi để hiện trong form. */
export const useSave = () => {
  const { dispatch } = useApp();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const run = async (task: () => Promise<unknown>, message: string): Promise<boolean> => {
    setSaving(true);
    setError(null);
    try {
      await task();
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
      return true;
    } catch (e) {
      setError(errorMessage(e));
      return false;
    } finally {
      setSaving(false);
    }
  };
  /** Nút ngoài form (bật / tắt): lỗi cũng báo bằng toast. */
  const runToast = async (task: () => Promise<unknown>, message: string): Promise<boolean> => {
    setSaving(true);
    try {
      await task();
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
      return true;
    } catch (e) {
      dispatch({ type: 'PUSH_TOAST', tone: 'danger', message: errorMessage(e) });
      return false;
    } finally {
      setSaving(false);
    }
  };
  return { saving, error, run, runToast };
};

export const FormModal = ({
  title,
  saving,
  error,
  submitLabel = 'Lưu',
  size,
  onClose,
  onSubmit,
  children,
}: {
  title: string;
  saving: boolean;
  error: string | null;
  submitLabel?: string;
  size?: 'md' | 'lg';
  onClose: () => void;
  onSubmit: () => void;
  children: ReactNode;
}) => (
  <Modal
    open
    size={size}
    title={title}
    onClose={onClose}
    footer={
      <>
        <Button variant="secondary" disabled={saving} onClick={onClose}>
          Hủy
        </Button>
        <Button disabled={saving} onClick={onSubmit}>
          {saving ? 'Đang lưu…' : submitLabel}
        </Button>
      </>
    }
  >
    <div className="space-y-4">
      {children}
      {error && <Alert tone="danger" title={error} />}
    </div>
  </Modal>
);

/** Ô số để trống được trong lúc gõ; giá trị rỗng hoặc sai là NaN. */
export const NumberField = ({
  label,
  value,
  onChange,
  suffix,
  hint,
  error,
  step,
  className,
}: {
  label: string;
  value: number;
  onChange: (n: number) => void;
  suffix?: string;
  hint?: ReactNode;
  error?: string | null;
  step?: number;
  className?: string;
}) => (
  <Field label={label} hint={hint} error={error} className={className}>
    <div className="relative">
      <Input
        type="number"
        inputMode="decimal"
        step={step ?? 'any'}
        value={Number.isNaN(value) ? '' : value}
        invalid={!!error}
        onChange={(e) => onChange(e.target.value === '' ? Number.NaN : Number(e.target.value))}
        className={suffix ? 'pr-16' : undefined}
      />
      {suffix && <span className="pointer-events-none absolute top-1/2 right-3.5 -translate-y-1/2 text-xs text-slate-400">{suffix}</span>}
    </div>
  </Field>
);

export const Loading = () => (
  <Card className="flex justify-center py-16">
    <Loader2 className="size-5 animate-spin text-slate-400" />
  </Card>
);

export const LoadError = ({ error, onRetry }: { error: unknown; onRetry: () => void }) => (
  <Alert tone="danger" title="Không tải được cấu hình" action={<Button size="sm" variant="secondary" onClick={onRetry}>Thử lại</Button>}>
    {errorMessage(error)}
  </Alert>
);

export const thCls = 'border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase';
