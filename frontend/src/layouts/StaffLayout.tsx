import { Outlet, useNavigate } from 'react-router-dom';
import { ClipboardList, HandCoins, LogOut, Phone, Ruler, UserRound } from 'lucide-react';
import { HOTLINE } from '@/features/customer/booking/constants';
import { isOpenJob } from '@/features/staff/constants';
import { canAccessSurvey, pendingSurveysOf, useCurrentStaffId } from '@/features/staff/session';
import { useCurrentUser, useProfileModal } from '@/features/auth/hooks';
import { useLogout } from '@/features/auth/session';
import { selectStaffJobs } from '@/features/staff/utils';
import { type MobileNavItem, MobileShell } from '@/layouts/MobileShell';
import type { UserMenuItem } from '@/layouts/shell';
import { ROUTES } from '@/routes/paths';
import { useApp } from '@/services/store/AppStore';

/** Khung của khu vực Nhân viên vận chuyển. */
export const StaffLayout = () => {
  const { state } = useApp();
  const staffId = useCurrentStaffId();
  const jobs = selectStaffJobs(state.orders, staffId);
  const surveys = pendingSurveysOf(state.orders, staffId);
  const surveyCount = surveys.length;
  const runningCount = jobs.filter(isOpenJob).length;
  // Chuông gồm cả đơn được phân khảo sát, không chỉ lệnh vận chuyển.
  const notificationIds = [...new Set([...surveys, ...jobs].map((o) => o.id))];
  const orderHref = (orderId: string) => (surveys.some((o) => o.id === orderId) ? ROUTES.staff.survey : ROUTES.staff.job(orderId));
  const logout = useLogout();
  const navigate = useNavigate();
  const { openProfile, profileModal } = useProfileModal();
  const user = useCurrentUser('STAFF');

  const nav: MobileNavItem[] = [
    { to: ROUTES.staff.jobs, label: 'Lệnh việc', icon: ClipboardList, badge: runningCount || undefined },
    // Mục Khảo sát chỉ hiện với người được Điều phối phân khảo sát.
    ...(canAccessSurvey(state.orders, staffId) ? [{ to: ROUTES.staff.survey, label: 'Khảo sát', icon: Ruler, badge: surveyCount || undefined }] : []),
  ];
  const accountMenu: UserMenuItem[] = [
    { label: 'Hồ sơ cá nhân', icon: UserRound, onClick: openProfile },
    { label: 'Phiếu lương', icon: HandCoins, onClick: () => navigate(ROUTES.staff.payslips) },
    { label: 'Gọi điều phối', icon: Phone, onClick: () => window.location.assign(HOTLINE.tel) },
    { label: 'Đăng xuất', icon: LogOut, danger: true, onClick: logout },
  ];

  return (
    <>
      <MobileShell nav={nav} user={user} userMenuItems={accountMenu} maxWidth="max-w-3xl" notificationOrderIds={notificationIds} notificationHref={orderHref}>
        <Outlet />
      </MobileShell>
      {profileModal}
    </>
  );
};
