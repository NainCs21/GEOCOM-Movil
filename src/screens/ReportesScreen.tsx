import React, { useState, useEffect } from 'react';
import { fetchAutenticado } from '../api/apiClient';
import {
  View,
  Text,
  StyleSheet,
  FlatList,
  TouchableOpacity,
  ActivityIndicator,
  Alert,
  Modal,
  TextInput,
  ScrollView,
  KeyboardAvoidingView,
  Platform,
} from 'react-native';
import * as Print from 'expo-print';
import * as Sharing from 'expo-sharing';
import * as FileSystem from 'expo-file-system/legacy';
import { API_URL } from '../api/config';
import { colors } from '../theme/colors';
import AppIcon from '../components/AppIcon';
import {
  formatearFechaIsoShort,
  obtenerFechaActualString,
  obtenerInicioMesString,
  obtenerMesAnteriorRango,
  obtenerUltimos7DiasRango,
} from '../utils/fechas';

interface Props {
  token: string;
  onBack?: () => void;
  showBack?: boolean;
}

export default function ReportesScreen({ token, onBack, showBack = true }: Props) {
  const [tab, setTab] = useState<'conductor' | 'gasolinera'>('conductor');
  const [datos, setDatos] = useState<any[]>([]);
  const [resumen, setResumen] = useState<any | null>(null);
  const [loading, setLoading] = useState(false);

  const [etiquetaPeriodo, setEtiquetaPeriodo] = useState('Este mes');
  const [desde, setDesde] = useState<string | null>(obtenerInicioMesString());
  const [hasta, setHasta] = useState<string | null>(obtenerFechaActualString());

  const [customModal, setCustomModal] = useState(false);
  const [customDesde, setCustomDesde] = useState('');
  const [customHasta, setCustomHasta] = useState('');
  const [detalleVisible, setDetalleVisible] = useState(false);
  const [detalle, setDetalle] = useState<any | null>(null);
  const [detalleLoading, setDetalleLoading] = useState(false);

  useEffect(() => {
    setLoading(true);
    const params = new URLSearchParams();
    if (desde) params.append('desde', desde);
    if (hasta) params.append('hasta', hasta);
    const qs = params.toString() ? `?${params.toString()}` : '';

    fetchAutenticado(`${API_URL}/reportes/resumen${qs}`, {
      headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
    }).then(async (r) => { if (!r.ok) throw new Error(''); return r.json(); }).then(setResumen).catch(() => setResumen(null));

    fetchAutenticado(`${API_URL}/reportes/por-${tab}${qs}`, {
      headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
    })
      .then((r) => r.json())
      .then((d) => setDatos(Array.isArray(d) ? d : d.data || []))
      .catch(() => setDatos([]))
      .finally(() => setLoading(false));
  }, [tab, desde, hasta, token]);

  const abrirSelectorPeriodo = () => {
    Alert.alert('Seleccionar periodo', undefined, [
      {
        text: 'Todo el periodo',
        onPress: () => {
          setEtiquetaPeriodo('Todo el periodo');
          setDesde(null);
          setHasta(null);
        },
      },
      {
        text: 'Este mes',
        onPress: () => {
          setEtiquetaPeriodo('Este mes');
          setDesde(obtenerInicioMesString());
          setHasta(obtenerFechaActualString());
        },
      },
      {
        text: 'Mes anterior',
        onPress: () => {
          const [d, h] = obtenerMesAnteriorRango();
          setEtiquetaPeriodo(`${formatearFechaIsoShort(d)} - ${formatearFechaIsoShort(h)}`);
          setDesde(d);
          setHasta(h);
        },
      },
      {
        text: 'Últimos 7 días',
        onPress: () => {
          const [d, h] = obtenerUltimos7DiasRango();
          setEtiquetaPeriodo(`${formatearFechaIsoShort(d)} - ${formatearFechaIsoShort(h)}`);
          setDesde(d);
          setHasta(h);
        },
      },
      {
        text: 'Personalizado…',
        onPress: () => {
          setCustomDesde(desde || obtenerInicioMesString());
          setCustomHasta(hasta || obtenerFechaActualString());
          setCustomModal(true);
        },
      },
      { text: 'Cancelar', style: 'cancel' },
    ]);
  };

  const formatearMonto = (num: number) =>
    Number(num || 0).toLocaleString('en-US', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    });

  const totalOrdenes = datos.reduce((acc, item) => acc + (Number(item.cantidad_ordenes) || 0), 0);
  const totalMonto = datos.reduce((acc, item) => acc + (Number(item.monto_total) || 0), 0);

  const exportarPdf = async () => {
    if (datos.length === 0) return;
    const esConductor = tab === 'conductor';
    const tituloReporte = esConductor
      ? 'Reporte de consumo por conductor'
      : 'Reporte de consumo por gasolinera';
    const columnaEntidad = esConductor ? 'Conductor' : 'Gasolinera';
    const periodoStr =
      !desde || !hasta
        ? 'Órdenes completadas, todo el periodo'
        : `Órdenes completadas del ${formatearFechaIsoShort(desde)} al ${formatearFechaIsoShort(hasta)}`;

    const fechaGen = new Date().toLocaleString('es-HN', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    });

    const filasHtml = datos
      .map((row, idx) => {
        const nombre = esConductor ? row.nombre_conductor : row.nombre_gasolinera;
        return `
          <tr>
            <td>${idx + 1}</td>
            <td>${nombre}</td>
            <td>${row.cantidad_ordenes}</td>
            <td style="text-align:right;">${formatearMonto(row.monto_total)}</td>
          </tr>
        `;
      })
      .join('');

    const html = `
      <html>
        <head>
          <meta charset="utf-8" />
          <style>
            body { font-family: Helvetica, Arial, sans-serif; padding: 32px; color: #24212D; }
            .brand { font-size: 11px; color: #24212D; margin-bottom: 6px; }
            h1 { font-size: 18px; margin: 0 0 6px 0; }
            .sub { font-size: 12px; color: #666270; margin: 2px 0; }
            table { width: 100%; border-collapse: collapse; margin-top: 18px; font-size: 12px; }
            th { background-color: #6042A6; color: #FFFFFF; text-align: left; padding: 8px; }
            td { border-bottom: 1px solid #E5E0EB; padding: 8px; }
            .total-row td { font-weight: bold; border-top: 2px solid #6042A6; border-bottom: none; }
          </style>
        </head>
        <body>
          <div class="brand">GEOCOM · Sistema de Órdenes de Combustible</div>
          <h1>${tituloReporte}</h1>
          <div class="sub">${periodoStr}</div>
          <div class="sub">Generado el ${fechaGen} por Administrador</div>

          <table>
            <thead>
              <tr>
                <th style="width:40px;">#</th>
                <th>${columnaEntidad}</th>
                <th style="width:80px;">Órdenes</th>
                <th style="width:100px; text-align:right;">Monto (L)</th>
              </tr>
            </thead>
            <tbody>
              ${filasHtml}
              <tr class="total-row">
                <td colspan="2">Total general</td>
                <td>${totalOrdenes}</td>
                <td style="text-align:right;">${formatearMonto(totalMonto)}</td>
              </tr>
            </tbody>
          </table>
        </body>
      </html>
    `;

    try {
      const { uri } = await Print.printToFileAsync({ html });
      await Sharing.shareAsync(uri, { mimeType: 'application/pdf', dialogTitle: 'Compartir reporte' });
    } catch {
      Alert.alert('Error', 'No se pudo generar el PDF');
    }
  };

  const mostrarDetalle = async (item: any) => {
    setDetalleLoading(true);
    setDetalleVisible(true);
    setDetalle(null);
    try {
      const id = tab === 'conductor' ? item.conductor_id : item.gasolinera_id;
      const params = new URLSearchParams();
      if (desde) params.append('desde', desde);
      if (hasta) params.append('hasta', hasta);
      const endpoint = tab === 'conductor' ? 'conductor' : 'gasolinera';
      const response = await fetchAutenticado(`${API_URL}/reportes/${endpoint}/${id}?${params.toString()}`, {
        headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
      });
      const json = await response.json();
      if (!response.ok) throw new Error(json.mensaje || json.message || 'No se pudo cargar el detalle del reporte.');
      setDetalle(json);
    } catch (e: any) {
      setDetalle({ error: e.message });
    } finally {
      setDetalleLoading(false);
    }
  };

  const exportarDetallePdf = async () => {
    const ordenesDetalle = detalle?.ordenes || [];
    if (!ordenesDetalle.length) return;
    const esc = (value: any) => String(value ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    const nombre = detalle?.conductor?.nombre || detalle?.gasolinera?.nombre || 'Detalle de reporte';
    const rows = ordenesDetalle.map((o: any) => `<tr><td>${esc(o.numero_orden)}</td><td>${esc(formatearFechaIsoShort(o.fecha_completada))}</td><td>${esc(o.gasolinera)}</td><td>${esc(o.conductor)}</td><td>${esc(o.destino)}</td><td>${esc(o.tipo_combustible)}</td><td style="text-align:right">L ${formatearMonto(o.monto)}</td></tr>`).join('');
    const html = `<html><head><meta charset="utf-8"/><style>body{font-family:Arial,sans-serif;padding:28px;color:#24212D}h1{font-size:18px}p{color:#666270;font-size:12px}table{width:100%;border-collapse:collapse;font-size:10px;margin-top:18px}th{background:#6042A6;color:#fff;text-align:left;padding:7px}td{border-bottom:1px solid #E5E0EB;padding:7px}</style></head><body><p>GEOCOM · Sistema de Órdenes de Combustible</p><h1>${esc(nombre)}</h1><p>${esc(etiquetaPeriodo)} · ${ordenesDetalle.length} órdenes · Total L ${formatearMonto(detalle?.resumen?.monto_total)}</p><table><thead><tr><th>Orden</th><th>Fecha</th><th>Gasolinera</th><th>Conductor</th><th>Destino</th><th>Combustible</th><th>Monto</th></tr></thead><tbody>${rows}</tbody></table></body></html>`;
    try { const { uri } = await Print.printToFileAsync({ html }); await Sharing.shareAsync(uri, { mimeType: 'application/pdf', dialogTitle: 'Compartir reporte detallado' }); }
    catch { Alert.alert('Error', 'No se pudo generar el PDF'); }
  };

  const exportarDetalleCsv = async () => {
    const ordenesDetalle = detalle?.ordenes || [];
    if (!ordenesDetalle.length) return;
    const quote = (value: any) => `"${String(value ?? '').replace(/"/g, '""')}"`;
    const filas = [['Orden', 'Fecha', 'Gasolinera', 'Conductor', 'Destino', 'Combustible', 'Monto (L)', 'Galones estimados', 'Kilómetros estimados'], ...ordenesDetalle.map((o: any) => [o.numero_orden, formatearFechaIsoShort(o.fecha_completada), o.gasolinera, o.conductor, o.destino, o.tipo_combustible, Number(o.monto || 0).toFixed(2), o.galones_estimados ?? '', o.km_estimados ?? ''])];
    const csv = '\uFEFF' + filas.map((fila) => fila.map(quote).join(',')).join('\r\n');
    try { const uri = `${FileSystem.cacheDirectory}reporte_detallado_${Date.now()}.csv`; await FileSystem.writeAsStringAsync(uri, csv, { encoding: FileSystem.EncodingType.UTF8 }); await Sharing.shareAsync(uri, { mimeType: 'text/csv', dialogTitle: 'Compartir reporte compatible con Excel' }); }
    catch { Alert.alert('Error', 'No se pudo exportar el reporte CSV.'); }
  };

  const grafica = datos.slice(0, 6);
  const maxGrafica = Math.max(1, ...grafica.map((item) => Number(item.monto_total) || 0));

  return (
    <View style={styles.flex}>
      <View style={styles.topHeader}>
        <View style={{ flexDirection: 'row', alignItems: 'center' }}>
          {showBack && onBack && (
            <TouchableOpacity onPress={onBack} style={styles.backBtn}>
              <Text style={{ fontSize: 22, color: colors.blanco }}>←</Text>
            </TouchableOpacity>
          )}
          <Text style={styles.topHeaderTitle}>Reportes</Text>
        </View>
        <TouchableOpacity
          onPress={exportarPdf}
          disabled={loading || datos.length === 0}
          style={[styles.btnPdf, (loading || datos.length === 0) && { opacity: 0.4 }]}
        >
          <AppIcon name="pdf" size={17} color={colors.blanco} />
          <Text style={styles.btnPdfText}>PDF</Text>
        </TouchableOpacity>
      </View>

      <View style={styles.toggleRow}>
        <TouchableOpacity
          style={[styles.toggleBtn, tab === 'conductor' && styles.toggleBtnActive]}
          onPress={() => setTab('conductor')}
        >
          <Text style={[styles.toggleText, tab === 'conductor' && styles.toggleTextActive]}>
            Por conductor
          </Text>
        </TouchableOpacity>
        <TouchableOpacity
          style={[styles.toggleBtn, tab === 'gasolinera' && styles.toggleBtnActive]}
          onPress={() => setTab('gasolinera')}
        >
          <Text style={[styles.toggleText, tab === 'gasolinera' && styles.toggleTextActive]}>
            Por gasolinera
          </Text>
        </TouchableOpacity>
      </View>

      <View style={styles.periodoBox}>
        <TouchableOpacity style={styles.btnPeriodo} onPress={abrirSelectorPeriodo}>
          <AppIcon name="calendar" size={18} color={colors.marca} />
          <Text style={styles.btnPeriodoText}>{etiquetaPeriodo}</Text>
        </TouchableOpacity>
      </View>

      <ScrollView style={styles.body} contentContainerStyle={styles.reportContent} keyboardShouldPersistTaps="handled">
        <View style={styles.cardResumen}>
          <Text style={styles.resumenTitulo}>
            {tab === 'conductor'
              ? 'Reporte de consumo por conductor'
              : 'Reporte de consumo por gasolinera'}
          </Text>
          <Text style={styles.resumenSub}>
            {!desde || !hasta
              ? 'Órdenes completadas, todo el periodo'
              : `Órdenes completadas del ${formatearFechaIsoShort(desde)} al ${formatearFechaIsoShort(hasta)}`}
          </Text>
          <Text style={styles.resumenTotales}>
            {totalOrdenes} órdenes · Total: L {formatearMonto(totalMonto)}
          </Text>
        </View>

        {!!resumen?.por_mes?.length && <View style={styles.chartCard}>
          <Text style={styles.chartTitle}>Consumo por mes</Text>
          {resumen.por_mes.map((point: any, index: number) => {
            const max = Math.max(1, ...resumen.por_mes.map((p: any) => Number(p.monto_total) || 0));
            const name = String(point.mes || '').replace('-', ' ');
            return <View key={`${point.mes}-${index}`} style={styles.chartRow}><Text style={styles.chartLabel}>{name} · {point.cantidad_ordenes} órdenes</Text><View style={styles.chartTrack}><View style={[styles.chartBar, { width: `${Math.max(2, Number(point.monto_total) / max * 100)}%` as any, backgroundColor: colors.marca }]} /></View><Text style={styles.chartValue}>L {formatearMonto(point.monto_total)}</Text></View>;
          })}
        </View>}
        {!!resumen?.por_combustible?.length && <View style={styles.chartCard}><Text style={styles.chartTitle}>Consumo por combustible</Text>{resumen.por_combustible.map((point: any, index: number) => { const max = Math.max(1, ...resumen.por_combustible.map((p: any) => Number(p.monto_total) || 0)); return <View key={`${point.tipo_combustible}-${index}`} style={styles.chartRow}><Text style={styles.chartLabel}>{point.tipo_combustible} · {point.cantidad_ordenes} órdenes</Text><View style={styles.chartTrack}><View style={[styles.chartBar, { width: `${Math.max(2, Number(point.monto_total) / max * 100)}%` as any, backgroundColor: [colors.abierta, colors.completada, '#E2A23A'][index % 3] }]} /></View><Text style={styles.chartValue}>L {formatearMonto(point.monto_total)}</Text></View>; })}</View>}

        {grafica.length > 0 && !loading && <View style={styles.chartCard}>
          <Text style={styles.chartTitle}>Comparativo de consumo</Text>
          {grafica.map((item, index) => {
            const name = item.nombre_conductor || item.nombre_gasolinera || `#${index + 1}`;
            const width = Math.max(2, (Number(item.monto_total) / maxGrafica) * 100);
            return <View key={`${name}-${index}`} style={styles.chartRow}>
              <Text style={styles.chartLabel} numberOfLines={1}>{name}</Text>
              <View style={styles.chartTrack}><View style={[styles.chartBar, { width: `${width}%` as any, backgroundColor: [colors.marca, colors.abierta, colors.completada, '#E2A23A', '#5185B8', '#7A64B2'][index % 6] }]} /></View>
              <Text style={styles.chartValue}>L {formatearMonto(item.monto_total)}</Text>
            </View>;
          })}
        </View>}

        {datos.map((item, index) => (
            <TouchableOpacity key={String(item.id || item.conductor_id || item.gasolinera_id || index)} style={styles.cardItem} onPress={() => mostrarDetalle(item)}>
              <Text style={styles.itemTitle}>
                {item.nombre_conductor || item.nombre_gasolinera}
              </Text>
              <Text style={styles.itemSubtitle}>
                {item.cantidad_ordenes} órdenes · L {formatearMonto(item.monto_total)}
              </Text>
            </TouchableOpacity>
        ))}
        {loading && <ActivityIndicator color={colors.marca} style={{ marginVertical: 24 }} />}
        {!loading && datos.length === 0 && <Text style={styles.emptyText}>No hay órdenes completadas en este periodo</Text>}
      </ScrollView>

      <Modal visible={customModal} transparent animationType="fade">
        <KeyboardAvoidingView
          style={styles.modalOverlay}
          behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
        >
          <View style={styles.modalCard}>
            <Text style={styles.resumenTitulo}>Seleccionar rango de fechas</Text>
            <Text style={styles.label}>Desde (AAAA-MM-DD)</Text>
            <TextInput
              style={styles.input}
              value={customDesde}
              onChangeText={setCustomDesde}
              placeholder="2026-11-01"
            />
            <Text style={styles.label}>Hasta (AAAA-MM-DD)</Text>
            <TextInput
              style={styles.input}
              value={customHasta}
              onChangeText={setCustomHasta}
              placeholder="2026-11-30"
            />
            <View style={{ flexDirection: 'row', gap: 10, marginTop: 18 }}>
              <TouchableOpacity
                style={styles.btnModalCancel}
                onPress={() => setCustomModal(false)}
              >
                <Text style={{ color: colors.textoSecundario, fontWeight: '700' }}>Cancelar</Text>
              </TouchableOpacity>
              <TouchableOpacity
                style={styles.btnModalOk}
                onPress={() => {
                  if (customDesde.trim() && customHasta.trim()) {
                    const d = customDesde.trim();
                    const h = customHasta.trim();
                    setDesde(d);
                    setHasta(h);
                    setEtiquetaPeriodo(`${formatearFechaIsoShort(d)} - ${formatearFechaIsoShort(h)}`);
                  }
                  setCustomModal(false);
                }}
              >
                <Text style={{ color: colors.blanco, fontWeight: '700' }}>Aplicar</Text>
              </TouchableOpacity>
            </View>
          </View>
        </KeyboardAvoidingView>
      </Modal>
      <Modal visible={detalleVisible} transparent animationType="slide" onRequestClose={() => setDetalleVisible(false)}>
        <View style={styles.modalOverlay}><View style={[styles.modalCard, styles.detailCard]}>
          <View style={styles.detailHeader}><Text style={styles.resumenTitulo}>{detalle?.conductor?.nombre || detalle?.gasolinera?.nombre || 'Detalle del reporte'}</Text><View style={{ flexDirection: 'row', gap: 12, alignItems: 'center' }}>{!!detalle?.ordenes?.length && <TouchableOpacity onPress={exportarDetallePdf}><Text style={styles.closeText}>PDF</Text></TouchableOpacity>}{!!detalle?.ordenes?.length && <TouchableOpacity onPress={exportarDetalleCsv}><Text style={styles.closeText}>CSV</Text></TouchableOpacity>}<TouchableOpacity onPress={() => setDetalleVisible(false)}><Text style={styles.closeText}>Cerrar</Text></TouchableOpacity></View></View>
          {detalleLoading ? <ActivityIndicator color={colors.marca} style={{ marginVertical: 28 }} /> : detalle?.error ? <Text style={styles.emptyText}>{detalle.error}</Text> : <>
            <Text style={styles.detailSummary}>Órdenes: {detalle?.resumen?.cantidad_ordenes ?? 0} · Total: L {formatearMonto(detalle?.resumen?.monto_total)}</Text>
            {!!detalle?.por_vehiculo?.length && <><Text style={styles.chartTitle}>Consumo por vehículo</Text>{detalle.por_vehiculo.map((v: any) => <Text key={v.id} style={styles.detailLine}>{v.placa} · {v.descripcion} · L {formatearMonto(v.monto_total)}</Text>)}</>}
            <Text style={styles.chartTitle}>Órdenes completadas</Text>
            <FlatList data={detalle?.ordenes || []} keyExtractor={(o: any) => String(o.orden_id)} ListEmptyComponent={<Text style={styles.emptyText}>No hay órdenes para mostrar.</Text>} renderItem={({ item: o }: any) => <View style={styles.orderRow}><Text style={styles.orderTitle}>{o.numero_orden} · {formatearFechaIsoShort(o.fecha_completada)}</Text><Text style={styles.detailLine}>{o.gasolinera} · {o.conductor}</Text><Text style={styles.detailLine}>{o.destino} · {o.tipo_combustible} · L {formatearMonto(o.monto)}</Text>{o.galones_estimados != null && <Text style={styles.detailLine}>{Number(o.galones_estimados).toFixed(2)} gal · {o.km_estimados ? `${Number(o.km_estimados).toFixed(1)} km estimados` : ''}</Text>}</View>} />
          </>}
        </View></View>
      </Modal>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, backgroundColor: colors.fondo },
  topHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    backgroundColor: colors.marca,
    paddingHorizontal: 16,
    paddingVertical: 14,
  },
  backBtn: { marginRight: 8, padding: 4 },
  topHeaderTitle: { fontSize: 18, fontWeight: '700', color: colors.blanco },
  btnPdf: {
    backgroundColor: 'rgba(255,255,255,0.18)',
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 14,
  },
  btnPdfText: { color: colors.blanco, fontWeight: '700', fontSize: 12 },
  toggleRow: { flexDirection: 'row', backgroundColor: colors.blanco, padding: 12, gap: 8 },
  toggleBtn: {
    flex: 1,
    height: 40,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colors.borde,
    justifyContent: 'center',
    alignItems: 'center',
  },
  toggleBtnActive: { backgroundColor: colors.marcaClaro, borderColor: colors.marca },
  toggleText: { fontSize: 13, color: colors.textoSecundario, fontWeight: '600' },
  toggleTextActive: { color: colors.marcaOscuro, fontWeight: '700' },
  periodoBox: {
    backgroundColor: colors.blanco,
    paddingHorizontal: 16,
    paddingBottom: 12,
  },
  btnPeriodo: {
    height: 44,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colors.borde,
    justifyContent: 'center',
    alignItems: 'center',
  },
  btnPeriodoText: { fontSize: 13, fontWeight: '600', color: colors.textoPrincipal },
  body: { flex: 1, paddingHorizontal: 16, paddingTop: 12 },
  reportContent: { paddingBottom: 120 },
  cardResumen: {
    backgroundColor: colors.marcaClaro,
    borderRadius: 16,
    padding: 16,
    marginBottom: 12,
  },
  chartCard: { backgroundColor: colors.blanco, borderRadius: 16, borderWidth: 1, borderColor: colors.borde, padding: 14, marginBottom: 12 },
  chartTitle: { fontSize: 14, fontWeight: '700', color: colors.textoPrincipal, marginBottom: 10, marginTop: 4 },
  chartRow: { marginBottom: 10 },
  chartLabel: { color: colors.textoSecundario, fontSize: 11, marginBottom: 3 },
  chartTrack: { height: 10, borderRadius: 8, backgroundColor: colors.fondo, overflow: 'hidden' },
  chartBar: { height: '100%', borderRadius: 8 },
  chartValue: { color: colors.textoPrincipal, fontSize: 11, fontWeight: '600', textAlign: 'right', marginTop: 2 },
  detailCard: { maxHeight: '86%' },
  detailHeader: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 },
  closeText: { color: colors.marca, fontWeight: '700' },
  detailSummary: { color: colors.marcaOscuro, fontWeight: '700', marginBottom: 14 },
  detailLine: { color: colors.textoSecundario, fontSize: 12, marginTop: 3 },
  orderRow: { borderTopWidth: 1, borderTopColor: colors.borde, paddingVertical: 10 },
  orderTitle: { color: colors.textoPrincipal, fontWeight: '700' },
  resumenTitulo: { fontSize: 16, fontWeight: '700', color: colors.textoPrincipal },
  resumenSub: { fontSize: 13, color: colors.textoSecundario, marginTop: 4 },
  resumenTotales: { fontSize: 14, fontWeight: '700', color: colors.marcaOscuro, marginTop: 8 },
  cardItem: {
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 16,
    borderWidth: 1,
    borderColor: colors.borde,
    marginBottom: 10,
  },
  itemTitle: { fontSize: 16, fontWeight: '700', color: colors.textoPrincipal },
  itemSubtitle: { fontSize: 13, color: colors.textoSecundario, marginTop: 2 },
  emptyText: { textAlign: 'center', color: colors.textoSecundario, marginTop: 40 },
  modalOverlay: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.55)',
    justifyContent: 'center',
    padding: 20,
  },
  modalCard: { backgroundColor: colors.blanco, borderRadius: 16, padding: 20 },
  label: { fontSize: 12, fontWeight: '700', color: colors.textoPrincipal, marginTop: 12, marginBottom: 4 },
  input: {
    backgroundColor: colors.fondo,
    borderWidth: 1,
    borderColor: colors.borde,
    borderRadius: 10,
    padding: 11,
    fontSize: 14,
  },
  btnModalCancel: {
    flex: 1,
    height: 44,
    borderRadius: 22,
    borderWidth: 1,
    borderColor: colors.borde,
    justifyContent: 'center',
    alignItems: 'center',
  },
  btnModalOk: {
    flex: 1,
    height: 44,
    borderRadius: 22,
    backgroundColor: colors.marca,
    justifyContent: 'center',
    alignItems: 'center',
  },
});
