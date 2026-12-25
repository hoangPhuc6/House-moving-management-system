import type { SurveyItem } from '@/types';

export type AssemblyKind = 'FURNITURE' | 'AIR_CONDITIONER';

export interface AssemblyLine {
  kind: AssemblyKind;
  /** Tên dịch vụ trong bảng giá. */
  label: string;
  unit: string;
  quantity: number;
  /** Tên các món được tính, hiện cho người khảo sát và ghi vào dòng báo giá. */
  itemNames: string[];
}

const KINDS: Record<AssemblyKind, { label: string; unit: string; service: RegExp }> = {
  FURNITURE: { label: 'Tháo lắp tủ / giường', unit: 'món', service: /tháo lắp.*(tủ|giường)/i },
  AIR_CONDITIONER: { label: 'Tháo lắp máy lạnh', unit: 'bộ', service: /tháo lắp.*(máy lạnh|điều h(òa|oà))/i },
};

/** Mẫu tìm dịch vụ tháo lắp trong bảng giá backend. */
export const assemblyServicePattern = (kind: AssemblyKind): RegExp => KINDS[kind].service;

const isAirConditioner = (name: string) => /máy lạnh|điều h(òa|oà)/i.test(name.normalize('NFC'));

/** Gom các món bật Tháo lắp thành dòng dịch vụ tính tiền: máy lạnh giá riêng, còn lại theo giá tủ / giường. */
export const assemblyLines = (items: Pick<SurveyItem, 'name' | 'qty' | 'disassemble'>[]): AssemblyLine[] =>
  (Object.keys(KINDS) as AssemblyKind[])
    .map((kind) => {
      const picked = items.filter((i) => i.disassemble && i.name.trim() && i.qty > 0 && isAirConditioner(i.name) === (kind === 'AIR_CONDITIONER'));
      return {
        kind,
        label: KINDS[kind].label,
        unit: KINDS[kind].unit,
        quantity: picked.reduce((sum, i) => sum + i.qty, 0),
        itemNames: picked.map((i) => (i.qty > 1 ? `${i.name.trim()} × ${i.qty}` : i.name.trim())),
      };
    })
    .filter((l) => l.quantity > 0);
