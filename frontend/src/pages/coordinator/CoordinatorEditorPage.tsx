import { QuoteAuditModule } from '@/features/coordinator/components/QuoteAuditModule';
import { useCoordinatorContext } from '@/features/coordinator/hooks';

/** /coordinator/editor?booking={id} — báo giá & nhật ký của đơn. */
export const CoordinatorEditorPage = () => {
  const { query } = useCoordinatorContext();
  return <QuoteAuditModule query={query} />;
};
