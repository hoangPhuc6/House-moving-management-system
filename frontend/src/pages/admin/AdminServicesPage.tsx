import { ServicesModule } from '@/features/admin/components/ServicesModule';
import { PricingConfigModule } from '@/features/admin/config/PricingConfigModule';
import { useAdminQuery } from '@/features/admin/hooks';
import { bridgeEnabled } from '@/services/store/apiBridge';

/** /admin/services — dịch vụ, giá km, quy định, khung giờ khảo sát. */
export const AdminServicesPage = () => {
  const query = useAdminQuery();
  return bridgeEnabled() ? <PricingConfigModule query={query} /> : <ServicesModule query={query} />;
};
