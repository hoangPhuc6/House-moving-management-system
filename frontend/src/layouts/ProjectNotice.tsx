import { GraduationCap } from 'lucide-react';

/** Đặt VITE_PROJECT_NOTICE=false để ẩn, ví dụ khi chụp màn hình cho báo cáo. */
export const SHOW_PROJECT_NOTICE = import.meta.env.VITE_PROJECT_NOTICE !== 'false';

/**
 * Dải thông báo cố định trên cùng mọi trang: đây là đồ án, không phải dịch vụ thật. Chiều cao là biến --notice-h
 * (index.css); các thanh dính trên cùng của layout lùi xuống theo biến này.
 */
export const ProjectNotice = () => (
  <div role="note" className="fixed inset-x-0 top-0 z-[55] flex h-(--notice-h) items-center justify-center gap-2 bg-amber-300 px-3 text-xs font-semibold text-slate-900 print:hidden">
    <GraduationCap className="size-4 shrink-0" aria-hidden />
    <span className="truncate sm:hidden">Đồ án môn học. Đừng nhập thông tin thật.</span>
    <span className="hidden truncate sm:inline">Đồ án môn học SE100, không cung cấp dịch vụ thật. Vui lòng không nhập thông tin thật và không chuyển tiền.</span>
  </div>
);
