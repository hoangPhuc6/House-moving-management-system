import { Link, Navigate, useParams } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { SurveyorDetail } from '@/features/staff/components/SurveyorDetail';
import { ROUTES } from '@/routes/paths';

/** /staff/survey/:surveyId — chi tiết lần khảo sát: đồ đạc, ảnh, ngày còn xe, gửi báo giá. */
export const StaffSurveyDetailPage = () => {
  const { surveyId = '' } = useParams();
  const id = Number(surveyId);
  if (!Number.isInteger(id) || id <= 0) return <Navigate to={ROUTES.staff.survey} replace />;
  return (
    <div className="space-y-3">
      <Link to={ROUTES.staff.survey} className="-ml-1 inline-flex h-10 items-center gap-1.5 rounded-xl px-2 text-sm font-semibold text-slate-600 hover:bg-slate-100">
        <ArrowLeft className="size-4" /> Khảo sát
      </Link>
      <SurveyorDetail key={id} surveyId={id} />
    </div>
  );
};
