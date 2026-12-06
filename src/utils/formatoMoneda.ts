export function formatearNumeroLempiras(valor: number | string | null | undefined): string {
  const num = Number(valor) || 0;
  return num.toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

export function formatearLempiras(valor: number | string | null | undefined): string {
  return `L ${formatearNumeroLempiras(valor)}`;
}