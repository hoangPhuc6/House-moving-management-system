import { LiveVehiclesModule } from '@/features/admin/components/LiveVehiclesModule';
import { VehiclesModule } from '@/features/admin/components/VehiclesModule';
import { useAdminQuery } from '@/features/admin/hooks';
import { bridgeEnabled } from '@/services/store/apiBridge';

/** /admin/vehicles — quản lý xe. */
export const AdminVehiclesPage = () => {
  const query = useAdminQuery();
  return bridgeEnabled() ? <LiveVehiclesModule query={query} /> : <VehiclesModule query={query} />;
};
