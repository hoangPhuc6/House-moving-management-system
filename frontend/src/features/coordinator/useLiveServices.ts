import { useEffect } from 'react';
import { catalogApi } from '@/features/customer/services/catalogApi';
import { useApiQuery } from '@/hooks/useApiQuery';
import { bridgeEnabled } from '@/services/store/apiBridge';
import { useCatalog } from '@/services/store/CatalogStore';

/** Khu Điều phối dùng bảng giá Admin đang đặt để thêm dịch vụ vào báo giá, thay cho bảng giá demo. */
export const useLiveServices = () => {
  const { dispatchCatalog } = useCatalog();
  const { data } = useApiQuery((s) => catalogApi.services(s), [], bridgeEnabled());
  useEffect(() => {
    if (!data) return;
    dispatchCatalog({
      type: 'HYDRATE_SERVICES',
      services: data.flatMap((g) =>
        g.services
          // Dịch vụ có mã do hệ thống tự cộng, không thêm tay.
          .filter((s) => !s.code)
          .map((s) => ({ id: String(s.id), group: g.code, name: s.name, description: s.description ?? '', unit: s.unit, basePrice: Number(s.basePrice), active: s.isActive })),
      ),
    });
  }, [data, dispatchCatalog]);
};
