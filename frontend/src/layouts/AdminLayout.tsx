import { useState } from 'react';
import { Outlet } from 'react-router-dom';
import { Banknote, BarChart3, Boxes, FileSearch, FileWarning, HandCoins, Tags, Ticket, Truck, Users, Wallet, Warehouse } from 'lucide-react';
import { initialAdminPeriod } from '@/features/admin/hooks';
import type { Period } from '@/features/admin/period';
import type { AdminOutletContext } from '@/features/admin/types';
import { useCurrentUser } from '@/features/auth/hooks';
import { managementPaymentApi } from '@/features/coordinator/services/coordinatorApi';
import { useApiQuery } from '@/hooks/useApiQuery';
import { AppShell, type NavItem } from '@/layouts/AppShell';
import { ROUTES } from '@/routes/paths';
import { isAwaitingIssue, isAwaitingReturnCheck } from '@/services/materials';
import { computeTotals } from '@/services/pricing';
import { bridgeEnabled } from '@/services/store/apiBridge';
import { useApp } from '@/services/store/AppStore';
import { claimsAwaiting } from '@/features/admin/components/ClaimsModule';

/** Khung của khu vực Admin: sidebar + ô tìm kiếm chung, các trang con hiển thị qua <Outlet />. */
export const AdminLayout = () => {
  const { state } = useApp();
  const [query, setQuery] = useState('');
  // Kỳ báo cáo dùng chung cho các tab (giữ nguyên khi chuyển tab) — mặc định tháng hiện tại.
  const [period, setPeriod] = useState<Period>(initialAdminPeriod);
  // Phiếu thủ kho phải xử lý: chờ xuất trước giờ đội xe tới nhận, và chờ kiểm nhận hàng đội mang trả.
  const slipsToHandle = state.orders.filter((o) => isAwaitingIssue(o) || isAwaitingReturnCheck(o)).length;
  // Khoản tiền Admin cần theo dõi / ghi nhận: đơn chờ cọc và đơn đã bàn giao còn nợ (khớp hai bảng ở trang Thanh toán).
  const paymentsToHandle = state.orders.filter(
    (o) => o.status === 'SURVEYED_PENDING_CONFIRM' || (o.status === 'PENDING_PAYMENT_OR_CLAIM' && computeTotals(o).remaining > 0),
  ).length;
  const live = bridgeEnabled();
  // Đếm lại mỗi lần danh sách đơn nạp lại
  const pendingRefunds = useApiQuery((s) => managementPaymentApi.search({ paymentType: 'REFUND', status: 'PENDING', size: 1 }, s), [state.orders], live);
  const user = useCurrentUser('ADMIN');

  const nav: NavItem[] = [
    { to: ROUTES.admin.dashboard, label: 'Dashboard & báo cáo', icon: BarChart3 },
    { to: ROUTES.admin.orders, label: 'Tra cứu đơn hàng', icon: FileSearch },
    {
      to: ROUTES.admin.settlement,
      label: 'Theo dõi quyết toán',
      icon: Warehouse,
      badge: state.orders.filter((o) => o.status === 'PENDING_PAYMENT_OR_CLAIM').length || undefined,
    },
    { to: ROUTES.admin.payments, label: 'Thanh toán & công nợ', icon: Wallet, badge: paymentsToHandle || undefined },
    {
      to: ROUTES.admin.finance,
      label: 'Hoàn tiền',
      icon: Banknote,
      badge: (live ? pendingRefunds.data?.totalElements : state.refunds.filter((r) => r.status === 'PENDING').length) || undefined,
    },
    {
      to: ROUTES.admin.claims,
      label: 'Duyệt chi bồi thường',
      icon: FileWarning,
      badge: claimsAwaiting(state.claims, 'ADMIN') || undefined,
      badgeTone: 'danger',
    },
    { to: ROUTES.admin.payroll, label: 'Lương nhân viên', icon: HandCoins },
    {
      to: ROUTES.admin.inventory,
      label: 'Kho & dụng cụ',
      icon: Boxes,
      badge: slipsToHandle || undefined,
    },
    { to: ROUTES.admin.vehicles, label: 'Quản lý xe', icon: Truck },
    { to: ROUTES.admin.services, label: 'Bảng giá & quy định', icon: Tags },
    { to: ROUTES.admin.vouchers, label: 'Voucher khuyến mãi', icon: Ticket },
    { to: ROUTES.admin.users, label: 'Tài khoản & phân quyền', icon: Users },
  ];
  const context: AdminOutletContext = { query, period, setPeriod };

  return (
    <AppShell
      nav={nav}
      workspaceLabel="Quản trị Kho & Tài chính"
      user={user}
      search={{ value: query, onChange: setQuery, placeholder: 'Tìm mã đơn, mã phiếu, tên khách…' }}
    >
      <Outlet context={context} />
    </AppShell>
  );
};
