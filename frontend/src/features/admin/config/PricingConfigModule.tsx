import { useSearchParams } from 'react-router-dom';
import { CalendarClock, ScrollText, Tags, Truck } from 'lucide-react';
import { PageHeader, Tabs } from '@/components/ui';
import { RulesTab } from './RulesTab';
import { ServicesTab } from './ServicesTab';
import { TimeSlotsTab } from './TimeSlotsTab';
import { VehicleTypesTab } from './VehicleTypesTab';

const TABS = [
  { id: 'services', label: 'Dịch vụ', icon: Tags },
  { id: 'vehicle-types', label: 'Loại xe và giá km', icon: Truck },
  { id: 'rules', label: 'Phí và quy định', icon: ScrollText },
  { id: 'time-slots', label: 'Khung giờ khảo sát', icon: CalendarClock },
] as const;
type TabId = (typeof TABS)[number]['id'];

/** Mọi con số hệ thống dùng để tính giá và áp quy định, lưu thẳng vào backend. */
export const PricingConfigModule = ({ query }: { query: string }) => {
  const [params, setParams] = useSearchParams();
  const tab = TABS.find((t) => t.id === params.get('tab'))?.id ?? 'services';
  return (
    <>
      <PageHeader eyebrow="Cấu hình" title="Bảng giá & quy định" />
      <Tabs<TabId> className="mb-4" value={tab} onChange={(id) => setParams({ tab: id }, { replace: true })} tabs={[...TABS]} />
      {tab === 'services' && <ServicesTab query={query} />}
      {tab === 'vehicle-types' && <VehicleTypesTab />}
      {tab === 'rules' && <RulesTab />}
      {tab === 'time-slots' && <TimeSlotsTab />}
    </>
  );
};
