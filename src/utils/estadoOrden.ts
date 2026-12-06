export const esOrdenAbierta = (estado?: string | null) =>
  estado === 'abierta' || estado === 'abierta_tarde';

export const esOrdenCompletada = (estado?: string | null) =>
  estado === 'completada' || estado === 'completada_tarde';

export const esOrdenTardia = (estado?: string | null) =>
  estado === 'abierta_tarde' || estado === 'completada_tarde';

