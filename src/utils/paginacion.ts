import { fetchAutenticado } from '../api/apiClient';

const MAX_PAGINAS = 20;
const TAMANO_PAGINA = 15;

export async function cargarTodasLasPaginas<T>(url: string, headers: Record<string, string>): Promise<T[]> {
  const todas: T[] = [];
  const separador = url.includes('?') ? '&' : '?';
  let pagina = 1;
  let ultimaPagina = 1;

  do {
    const response = await fetchAutenticado(`${url}${separador}page=${pagina}`, { headers });
    if (!response.ok) throw new Error('No se pudieron cargar todos los registros.');
    const json = await response.json();
    const lista: T[] = Array.isArray(json) ? json : json.data || [];
    todas.push(...lista);

    const metadata = json.meta || json.pagination || json;
    const indicada = Number(metadata.last_page);
    const total = Number(metadata.total);
    const porPagina = Number(metadata.per_page) || TAMANO_PAGINA;
    ultimaPagina = Number.isFinite(indicada) && indicada > 0
      ? indicada
      : total > 0
      ? Math.ceil(total / porPagina)
      : lista.length >= porPagina
      ? pagina + 1
      : pagina;
    pagina += 1;
  } while (pagina <= ultimaPagina && pagina <= MAX_PAGINAS);

  return todas;
}

export function mesLocalActual(): string {
  const ahora = new Date();
  return `${ahora.getFullYear()}-${String(ahora.getMonth() + 1).padStart(2, '0')}`;
}

export function rangoDeMes(mes: string): { desde: string; hasta: string } {
  const [anio, numeroMes] = mes.split('-').map(Number);
  const ultimoDia = new Date(anio, numeroMes, 0).getDate();
  return { desde: `${mes}-01`, hasta: `${mes}-${String(ultimoDia).padStart(2, '0')}` };
}

export function etiquetaMes(mes: string): string {
  const [anio, numeroMes] = mes.split('-').map(Number);
  return new Date(anio, numeroMes - 1, 1).toLocaleDateString('es-HN', { month: 'long', year: 'numeric' });
}
