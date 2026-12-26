import { matchPath, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { CircleHelp, History, Home, LogOut, Phone, Plus, UserRound } from 'lucide-react';
import { useCurrentUser, useProfileModal } from '@/features/auth/hooks';
import { useLogout } from '@/features/auth/session';
import { HOTLINE } from '@/features/customer/booking/constants';
import { useMyOrders } from '@/features/customer/useMyOrders';
import { isOpenOrder, needsAction } from '@/features/customer/utils';
import { type MobileNavItem, MobileShell } from '@/layouts/MobileShell';
import type { UserMenuItem } from '@/layouts/shell';
import { ROUTES } from '@/routes/paths';

/** Khung của khu vực Khách hàng: thanh điều hướng + <Outlet /> cho các trang con. */
export const CustomerLayout = () => {
  const logout = useLogout();
  const { openProfile, profileModal } = useProfileModal();
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const user = useCurrentUser('CUSTOMER');
  const { orders: myOrders } = useMyOrders();
  const actionCount = myOrders.filter(isOpenOrder).filter(needsAction).length;

  const nav: MobileNavItem[] = [
    { to: ROUTES.customer.orders, label: 'Đơn hàng', icon: Home, badge: actionCount || undefined },
    { to: ROUTES.customer.create, label: 'Đặt mới', icon: Plus, primary: true },
    { to: ROUTES.customer.history, label: 'Lịch sử', icon: History },
  ];
  const accountMenu: UserMenuItem[] = [
    { label: 'Hồ sơ cá nhân', icon: UserRound, onClick: openProfile },
    { label: 'Chính sách & hỏi đáp', icon: CircleHelp, onClick: () => navigate(`${ROUTES.home}#faq`) },
    { label: `Gọi hỗ trợ ${HOTLINE.display}`, icon: Phone, onClick: () => window.location.assign(HOTLINE.tel) },
    { label: 'Đăng xuất', icon: LogOut, danger: true, onClick: logout },
  ];

  // Trang tạo đơn và chi tiết đơn (có thể kèm cột danh sách bên trái) cần vùng nội dung rộng hơn.
  const wide = pathname === ROUTES.customer.create || matchPath('/customer/orders/:orderId', pathname) !== null;
  /** Thông báo dẫn tới chi tiết đơn: đơn đang mở → tab Đơn hàng, đơn đã đóng → Lịch sử. */
  const orderHref = (orderId: string) => {
    const o = myOrders.find((x) => x.id === orderId);
    return o && !isOpenOrder(o) ? ROUTES.customer.historyOrder(orderId) : ROUTES.customer.order(orderId);
  };

  return (
    <>
      <MobileShell
        nav={nav}
        user={user}
        userMenuItems={accountMenu}
        notificationOrderIds={myOrders.map((o) => o.id)}
        notificationHref={orderHref}
        maxWidth={wide ? 'max-w-6xl' : 'max-w-5xl'}
      >
        <Outlet />
      </MobileShell>
      {profileModal}
    </>
  );
};
