import { Loader2 } from 'lucide-react';

/** Chờ lần nạp dữ liệu thật đầu tiên. */
export const PageLoading = ({ label }: { label: string }) => (
  <div className="flex items-center justify-center gap-2 py-16 text-sm text-slate-500">
    <Loader2 className="size-4 animate-spin" /> Đang tải {label}…
  </div>
);
