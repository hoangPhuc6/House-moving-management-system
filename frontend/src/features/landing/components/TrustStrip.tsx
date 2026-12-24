import { usePolicies, type Policies } from '@/hooks/usePolicies';
import { CalendarClock, Clock, Headset, QrCode, ShieldCheck } from 'lucide-react';

/** Các cam kết đang áp dụng trong quy trình đặt và thực hiện đơn. */
const commitmentsOf = (p: Policies) => [
  { icon: Headset, label: 'Khảo sát miễn phí' },
  { icon: QrCode, label: `Cọc ${p.depositPercent}% qua VietQR` },
  { icon: CalendarClock, label: `Dời lịch miễn phí trước ${p.rescheduleLockHours}h` },
  { icon: Clock, label: `${p.waitFreeMinutes} phút chờ đầu miễn phí` },
  { icon: ShieldCheck, label: 'Bồi thường theo biên bản' },
];

export const TrustStrip = () => {
  const policies = usePolicies();
  return (
  <section className="border-b border-slate-200 bg-white py-8">
    <div className="mx-auto grid max-w-7xl grid-cols-2 gap-x-6 gap-y-4 px-4 sm:grid-cols-3 sm:px-6 lg:grid-cols-5">
      {commitmentsOf(policies).map(({ icon: Icon, label }) => (
        <div key={label} className="flex items-center justify-center gap-2 text-sm font-semibold text-slate-600">
          <Icon className="size-4 shrink-0 text-brand" /> {label}
        </div>
      ))}
    </div>
  </section>
  );
};
