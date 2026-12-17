import { Navigate, useSearchParams } from 'react-router-dom';
import { ROUTES } from '@/routes/paths';

/** /coordinator/editor?booking={id} — đường dẫn cũ, chuyển sang chi tiết đơn (mục Khảo sát & Báo giá). */
export const CoordinatorEditorPage = () => {
  const [params] = useSearchParams();
  const id = Number(params.get('booking'));
  return <Navigate to={id > 0 ? `${ROUTES.coordinator.orderDetail(id)}?tab=quote` : ROUTES.coordinator.orders} replace />;
};
