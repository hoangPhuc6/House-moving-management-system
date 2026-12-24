import { FinanceModule } from '@/features/admin/components/FinanceModule';
import { LiveRefundsModule } from '@/features/admin/components/LiveRefundsModule';
import { bridgeEnabled } from '@/services/store/apiBridge';

/** /admin/finance — hoàn tiền; bản demo có thêm sổ cái. */
export const AdminFinancePage = () => (bridgeEnabled() ? <LiveRefundsModule /> : <FinanceModule />);
