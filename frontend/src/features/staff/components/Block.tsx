import { type ReactNode } from 'react';
import { type LucideIcon } from 'lucide-react';
import { cx } from '@/components/ui';

export const Block = ({
  title,
  icon: Icon,
  right,
  accent = false,
  children,
}: {
  title: string;
  icon?: LucideIcon;
  right?: ReactNode;
  /** Icon nền cam + tiêu đề lớn hơn: dùng cho form dài nhiều phần (khảo sát). */
  accent?: boolean;
  children: ReactNode;
}) => (
  <section className="rounded-2xl bg-white p-4 ring-1 ring-slate-200">
    <div className="mb-3 flex items-center justify-between">
      <h3 className={cx('flex items-center font-semibold text-slate-900', accent ? 'gap-2.5 text-base' : 'gap-2 text-sm')}>
        {Icon &&
          (accent ? (
            <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-brand/10 text-brand">
              <Icon className="size-4" />
            </span>
          ) : (
            <Icon className="size-4 text-slate-400" />
          ))}
        {title}
      </h3>
      {right}
    </div>
    {children}
  </section>
);
