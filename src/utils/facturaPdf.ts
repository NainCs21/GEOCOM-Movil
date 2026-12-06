import * as Print from 'expo-print';
import * as Sharing from 'expo-sharing';
import { formatoLegible } from './fechas';

function formatearMonto(num: number): string {
  return Number(num || 0).toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

function escaparHtml(texto: any): string {
  return String(texto ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function etiquetaEstadoPdf(est: string): string {
  switch (est) {
    case 'pendiente':
      return 'PENDIENTE';
    case 'abierta':
      return 'ABIERTA';
    case 'completada':
      return 'COMPLETADA';
    case 'vencida':
      return 'VENCIDA';
    case 'rehabilitada':
      return 'REHABILITADA';
    case 'tarde':
    case 'tardio':
    case 'completado_tardio':
      return 'COMPLETADO TARDÍO';
    default:
      return (est || '').toUpperCase();
  }
}

export async function generarYCompartirFacturaPdf(
  orden: any,
  generadoPor?: string
): Promise<void> {
  const lineas: any[] = orden.detalles || [];
  const montoTotal = lineas.reduce(
    (acc: number, l: any) => acc + (parseFloat(l.monto) || 0),
    0
  );

  const conductorNombre =
    orden.conductor?.usuario?.name ||
    orden.solicitud?.conductor?.usuario?.name ||
    `Conductor #${orden.conductor_id || '—'}`;

  const vehiculoPlaca =
    orden.vehiculo?.placa ||
    orden.solicitud?.vehiculo?.placa ||
    lineas.find((l: any) => l.vehiculo?.placa)?.vehiculo?.placa ||
    '—';

  const gasolineraNombre = orden.gasolinera?.nombre || 'Por definir';
  const gasolineraDir = orden.gasolinera?.direccion || '';
  const actividad =
    orden.solicitud?.descripcion_actividad || orden.descripcion_actividad || '—';

  const fechaCreacion = orden.created_at ? formatoLegible(orden.created_at) : '—';
  const fechaGen = new Date().toLocaleString('es-HN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });

  const filasHtml = lineas
    .map((l: any, idx: number) => {
      const esMgp = l.tipo_destino === 'mgp' || !l.vehiculo_id;
      const destino = !esMgp
        ? l.vehiculo?.placa || 'Vehículo'
        : l.descripcion_mgp || 'Planta generadora (MGP)';
      const comb = l.tipo_combustible || '—';
      const evidenciasCount = (l.evidencias || []).length;
      const evidenciasReq = esMgp ? 3 : 4;

      return `
        <tr>
          <td>${idx + 1}</td>
          <td>${escaparHtml(destino)}</td>
          <td>${escaparHtml(comb)}</td>
          <td>${evidenciasCount}/${evidenciasReq}</td>
          <td style="text-align:right;">L ${formatearMonto(l.monto)}</td>
        </tr>
      `;
    })
    .join('');

  const justificacion =
    orden.justificacion_tardanza ||
    lineas.find((l: any) => l.justificacion_tardanza)?.justificacion_tardanza ||
    null;

  const justificacionHtml = justificacion
    ? `
      <div class="justif-box">
        <strong>Justificación de entrega tardía:</strong><br/>
        ${escaparHtml(justificacion)}
      </div>
    `
    : '';

  const html = `
    <html>
      <head>
        <meta charset="utf-8" />
        <style>
          body { font-family: Helvetica, Arial, sans-serif; padding: 32px; color: #24212D; }
          .brand { font-size: 11px; color: #6042A6; font-weight: bold; letter-spacing: 0.5px; }
          .header-row { display: flex; justify-content: space-between; align-items: flex-start; margin-top: 6px; border-bottom: 2px solid #6042A6; padding-bottom: 14px; }
          h1 { font-size: 20px; margin: 0; color: #24212D; }
          .badge { display: inline-block; background-color: #EDE7F6; color: #6042A6; font-weight: bold; font-size: 11px; padding: 4px 10px; border-radius: 10px; margin-top: 6px; }
          .meta-right { text-align: right; font-size: 11px; color: #666270; }
          .info-grid { width: 100%; margin-top: 18px; border-collapse: collapse; }
          .info-grid td { width: 50%; vertical-align: top; padding: 8px 10px; background: #F8F7FA; border: 1px solid #E5E0EB; font-size: 12px; }
          .info-label { font-size: 10px; font-weight: bold; color: #666270; text-transform: uppercase; margin-bottom: 3px; }
          table.items { width: 100%; border-collapse: collapse; margin-top: 20px; font-size: 12px; }
          table.items th { background-color: #6042A6; color: #FFFFFF; text-align: left; padding: 9px 8px; }
          table.items td { border-bottom: 1px solid #E5E0EB; padding: 9px 8px; }
          .total-row td { font-weight: bold; font-size: 13px; border-top: 2px solid #6042A6; border-bottom: none; background: #F5F1FC; }
          .justif-box { margin-top: 16px; padding: 12px; background: #F5F1FC; border-left: 3px solid #6042A6; font-size: 12px; }
          .footer { margin-top: 32px; font-size: 10px; color: #666270; text-align: center; border-top: 1px solid #E5E0EB; padding-top: 10px; }
        </style>
      </head>
      <body>
        <div class="brand">GEOCOM · COMPROBANTE DE ORDEN DE COMBUSTIBLE</div>
        <div class="header-row">
          <div>
            <h1>Orden #${escaparHtml(orden.numero_orden)}</h1>
            <div class="badge">${escaparHtml(etiquetaEstadoPdf(orden.estado))}</div>
          </div>
          <div class="meta-right">
            <div><strong>Fecha de emisión:</strong> ${escaparHtml(fechaCreacion)}</div>
            <div><strong>Impreso:</strong> ${escaparHtml(fechaGen)}</div>
            ${generadoPor ? `<div><strong>Generado por:</strong> ${escaparHtml(generadoPor)}</div>` : ''}
          </div>
        </div>

        <table class="info-grid">
          <tr>
            <td>
              <div class="info-label">Conductor asignado</div>
              <div><strong>${escaparHtml(conductorNombre)}</strong></div>
              <div style="margin-top:4px; color:#666270;">Vehículo principal: ${escaparHtml(vehiculoPlaca)}</div>
            </td>
            <td>
              <div class="info-label">Estación de servicio</div>
              <div><strong>${escaparHtml(gasolineraNombre)}</strong></div>
              <div style="margin-top:4px; color:#666270;">${escaparHtml(gasolineraDir)}</div>
            </td>
          </tr>
          <tr>
            <td colspan="2">
              <div class="info-label">Actividad / Motivo de solicitud</div>
              <div>${escaparHtml(actividad)}</div>
            </td>
          </tr>
        </table>

        <table class="items">
          <thead>
            <tr>
              <th style="width:36px;">#</th>
              <th>Destino / Unidad</th>
              <th style="width:110px;">Combustible</th>
              <th style="width:85px;">Evidencias</th>
              <th style="width:115px; text-align:right;">Monto autorizado</th>
            </tr>
          </thead>
          <tbody>
            ${filasHtml}
            <tr class="total-row">
              <td colspan="4">TOTAL AUTORIZADO</td>
              <td style="text-align:right;">L ${formatearMonto(montoTotal)}</td>
            </tr>
          </tbody>
        </table>

        ${justificacionHtml}

        <div class="footer">
          Documento generado automáticamente por GEOCOM Móvil · Control de Flota y Combustible
        </div>
      </body>
    </html>
  `;

  const { uri } = await Print.printToFileAsync({ html });
  await Sharing.shareAsync(uri, {
    mimeType: 'application/pdf',
    dialogTitle: `Factura Orden #${orden.numero_orden}`,
  });
}