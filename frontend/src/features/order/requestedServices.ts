/** Các cỡ thùng ("Thùng carton 40x30x30 (nhỏ)"...); khách chỉ chọn chung là cần thùng, cỡ và số lượng chốt khi khảo sát. */
export const isCarton = (serviceName: string): boolean => /^thùng/i.test(serviceName.normalize('NFC'));

export const CARTON_LABEL = 'Thùng carton';

/**
 * Tên dịch vụ khách đã chọn, viết cho người đọc. Khách trọn gói chỉ bật / tắt nên không có số lượng; đơn cũ có nhập số
 * lượng thì vẫn hiện.
 */
export const requestedLabels = (names: string[], qty: Record<string, number> = {}): string[] => {
  const label = (n: string) => ((qty[n] ?? 0) > 1 ? `${n} ×${qty[n]}` : n);
  const cartons = names.filter(isCarton);
  const merged = cartons.length > 1 && cartons.every((n) => (qty[n] ?? 1) <= 1);
  if (!merged) return names.map(label);
  return [CARTON_LABEL, ...names.filter((n) => !isCarton(n)).map(label)];
};
