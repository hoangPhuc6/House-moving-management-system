import { useEffect, useState } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { CalendarDays, CalendarRange, ClipboardCheck, ClipboardList, FileWarning, ListTodo, Siren, Truck } from 'lucide-react';
import { Alert, Button } from '@/components/ui';
import { useCurrentUser } from '@/features/auth/hooks';
import { incidentApi, managementClaimApi } from '@/features/coordinator/services/coordinatorApi';
import type { CoordinatorOutletContext } from '@/features/coordinator/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { AppShell, type NavItem } from '@/layouts/AppShell';
import { ROUTES } from '@/routes/paths';

/** Khung của khu vực Điều phối viên. Giữ từ khóa tìm kiếm và số sự cố xe chưa xử lý cho các trang con. */
export const CoordinatorLayout = () => {
  const user = useCurrentUser('COORDINATOR');
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const [query, setQuery] = useState('');
  const reported = useApiQuery((s) => incidentApi.list({ status: 'REPORTED', size: 1 }, s), []);
  const incidents = reported.data?.totalElements ?? 0;
  const openClaims = useApiQuery((s) => managementClaimApi.list({ status: 'OPEN', size: 1 }, s), []);
  const claims = openClaims.data?.totalElements ?? 0;

  // Leader báo sự cố từ hiện trường: kiểm lại mỗi phút để không bỏ sót.
  const { reload } = reported;
  useEffect(() => {
    const t = window.setInterval(() => {
      reload();
      openClaims.reload();
    }, 60_000);
    return () => window.clearInterval(t);
  }, [reload, openClaims.reload]);

  const nav: NavItem[] = [
    { to: ROUTES.coordinator.queue, label: 'Việc cần làm', icon: ListTodo },
    { to: ROUTES.coordinator.orders, label: 'Đơn hàng', icon: ClipboardList },
    { to: ROUTES.coordinator.surveys, label: 'Phân khảo sát', icon: ClipboardCheck },
    { to: ROUTES.coordinator.truckReview, label: 'Duyệt đơn thuê xe', icon: Truck },
    { to: ROUTES.coordinator.dispatch, label: 'Xếp xe & người', icon: CalendarRange },
    { to: ROUTES.coordinator.schedule, label: 'Lịch xe & nhân sự', icon: CalendarDays },
    { to: ROUTES.coordinator.incident, label: 'Sự cố khẩn cấp', icon: Siren, badge: incidents || undefined, badgeTone: 'danger' },
    { to: ROUTES.coordinator.claims, label: 'Khiếu nại', icon: FileWarning, badge: claims || undefined, badgeTone: 'danger' },
  ];

  const context: CoordinatorOutletContext = { query, openIncidents: incidents, reloadIncidents: reload };

  return (
    <AppShell
      nav={nav}
      workspaceLabel="Trung tâm điều phối"
      user={user}
      search={{
        value: query,
        onChange: (v) => {
          setQuery(v);
          if (pathname !== ROUTES.coordinator.orders) navigate(ROUTES.coordinator.orders);
        },
        placeholder: 'Tìm mã đơn, tên hoặc số điện thoại người liên hệ…',
      }}
    >
      {incidents > 0 && pathname !== ROUTES.coordinator.incident && (
        <Alert
          tone="danger"
          icon={Siren}
          className="mb-4"
          title={`${incidents} sự cố xe đang chờ xử lý`}
          action={
            <Button size="sm" variant="danger" onClick={() => navigate(ROUTES.coordinator.incident)}>
              Xử lý ngay
            </Button>
          }
        >
          Đổi xe, đổi tài xế hoặc xác nhận sửa tại chỗ để đội tiếp tục chuyến.
        </Alert>
      )}
      <Outlet context={context} />
    </AppShell>
  );
};
