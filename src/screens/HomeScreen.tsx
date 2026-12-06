import React, { useState, useEffect, useCallback } from 'react';
import { fetchAutenticado } from '../api/apiClient';
import {
  View,
  Text,
  StyleSheet,
  ScrollView,
  TouchableOpacity,
  FlatList,
  RefreshControl,
  Image,
  Modal,
} from 'react-native';
import Svg, { Rect, Line, Text as SvgText } from 'react-native-svg';
import { API_URL } from '../api/config';
import { colors } from '../theme/colors';
import { formatearFechaIsoShort, formatoLegible, parseFechaIso } from '../utils/fechas';
import AppIcon from '../components/AppIcon';
import { esOrdenAbierta } from '../utils/estadoOrden';

interface Props {
  user: any;
  token: string;
  unreadCount?: number;
  setScreen: (s: string) => void;
  onOpenOrder: (id: number) => void;
  onOpenNuevaSolicitud: () => void;
  onOpenOrdersStatus: (status: string) => void;
}

export default function HomeScreen({
  user,
  token,
  unreadCount = 0,
  setScreen,
  onOpenOrder,
  onOpenNuevaSolicitud,
  onOpenOrdersStatus,
}: Props) {
  const [ordenes, setOrdenes] = useState<any[]>([]);
  const [conteosOrdenes, setConteosOrdenes] = useState({ abiertas: 0, completadas: 0, vencidas: 0 });
  const [pendientesCount, setPendientesCount] = useState(0);
  const [refreshing, setRefreshing] = useState(false);
  const [preciosCombustible, setPreciosCombustible] = useState<any[]>([]);
  const [historialPrecios, setHistorialPrecios] = useState<any[]>([]);
  const [historialVisible, setHistorialVisible] = useState(false);
  const [combustibleHistorial, setCombustibleHistorial] = useState('diesel');

  const esConductor = user?.rol === 'conductor';
  const esAdmin = user?.rol === 'admin';

  const cargarDatos = useCallback(async () => {
    setRefreshing(true);
    const headers = { Accept: 'application/json', Authorization: `Bearer ${token}` };
    try {
      if (esConductor) {
        const res = await fetchAutenticado(`${API_URL}/ordenes`, { headers });
        const json = await res.json();
        const lista = Array.isArray(json) ? json : json.data || [];
        setOrdenes(
          lista.filter((o: any) => {
            const est = (o.estado || '').toLowerCase();
            return est === 'pendiente' || esOrdenAbierta(est);
          })
        );
      } else {
        const [solRes, abiertasRes, completadasRes, vencidasRes] = await Promise.all([
          fetchAutenticado(`${API_URL}/solicitudes`, { headers }),
          fetchAutenticado(`${API_URL}/ordenes?estado=abierta,abierta_tarde`, { headers }),
          fetchAutenticado(`${API_URL}/ordenes?estado=completada,completada_tarde`, { headers }),
          fetchAutenticado(`${API_URL}/ordenes?estado=vencida`, { headers }),
        ]);
        if (!solRes.ok || !abiertasRes.ok || !completadasRes.ok || !vencidasRes.ok) {
          throw new Error('No se pudieron cargar los conteos del inicio.');
        }
        const [solJson, abiertasJson, completadasJson, vencidasJson] = await Promise.all([
          solRes.json(), abiertasRes.json(), completadasRes.json(), vencidasRes.json(),
        ]);
        const solList = Array.isArray(solJson) ? solJson : solJson.data || [];
        const abrirLista = Array.isArray(abiertasJson) ? abiertasJson : abiertasJson.data || [];
        const totalDe = (json: any, lista: any[]) => Number(json.total ?? json.meta?.total ?? json.pagination?.total ?? lista.length);
        setPendientesCount(solList.filter((s: any) => s.estado === 'pendiente').length);
        setConteosOrdenes({
          abiertas: totalDe(abiertasJson, abrirLista),
          completadas: totalDe(completadasJson, Array.isArray(completadasJson) ? completadasJson : completadasJson.data || []),
          vencidas: totalDe(vencidasJson, Array.isArray(vencidasJson) ? vencidasJson : vencidasJson.data || []),
        });
        setOrdenes(abrirLista);
      }
    } catch {
    } finally {
      setRefreshing(false);
    }
  }, [esConductor, token]);

  useEffect(() => {
    cargarDatos();
  }, [cargarDatos]);

  useEffect(() => {
    if (esConductor) return;
    const headers = { Accept: 'application/json', Authorization: `Bearer ${token}` };
    Promise.all([
      fetchAutenticado(`${API_URL}/combustibles?ciudad=san_pedro_sula`, { headers }).then((r) => r.json()),
      fetchAutenticado(`${API_URL}/combustibles/historial?semanas=12`, { headers }).then((r) => r.json()),
    ]).then(([precios, historial]) => {
      setPreciosCombustible(Array.isArray(precios) ? precios : []);
      setHistorialPrecios(Array.isArray(historial?.semanas) ? historial.semanas : []);
    }).catch(() => {
      setPreciosCombustible([]);
      setHistorialPrecios([]);
    });
  }, [esConductor, token]);

  const etiquetaEstado = (est: string) => {
    switch (est) {
      case 'pendiente':
        return 'PENDIENTE';
      case 'abierta':
        return 'ABIERTA';
      case 'completada':
        return 'COMPLETADA';
      case 'vencida':
        return 'VENCIDA';
      case 'abierta_tarde':
        return 'ABIERTA TARDE';
      case 'completada_tarde':
        return 'COMPLETADA TARDE';
      default:
        return (est || '').toUpperCase();
    }
  };

  const colorBadge = (est: string) => {
    switch (est) {
      case 'pendiente':
        return { bg: colors.pendienteFondo, fg: colors.pendiente };
      case 'abierta':
        return { bg: colors.abiertaFondo, fg: colors.abierta };
      case 'completada':
        return { bg: colors.completadaFondo, fg: colors.completada };
      case 'vencida':
      case 'completada_tarde':
        return { bg: colors.vencidaFondo, fg: colors.vencida };
      case 'abierta_tarde':
        return { bg: colors.abiertaFondo, fg: colors.marca };
      default:
        return { bg: colors.pendienteFondo, fg: colors.pendiente };
    }
  };

  if (esConductor) {
    const hour = new Date().getHours();
    const saludo = hour < 12 ? 'Buen día' : hour < 18 ? 'Buenas tardes' : 'Buenas noches';
    return (
      <View style={styles.flex}>
        <View style={styles.topHeader}>
          <Text style={[styles.topHeaderTitle, { flex: 1 }]}>{saludo}, {(user?.nombre || '').split(' ')[0]}</Text>
        </View>

        <FlatList
          data={ordenes}
          keyExtractor={(item) => String(item.id)}
          contentContainerStyle={{ paddingHorizontal: 20, paddingTop: 16, paddingBottom: 88 }}
          ListHeaderComponent={(
            <View style={styles.conductorHero}>
              <Image source={require('../../assets/logo_gestcom.png')} style={styles.conductorLogo} resizeMode="contain" />
              <View style={{ flex: 1 }}>
                <Text style={styles.conductorHeroTitle}>Tus órdenes pendientes</Text>
                <Text style={styles.conductorHeroSub}>Toca una orden para ver sus detalles y abrirla</Text>
              </View>
            </View>
          )}
          refreshControl={<RefreshControl refreshing={refreshing} onRefresh={cargarDatos} />}
          renderItem={({ item }) => {
            const b = colorBadge(item.estado);
            return (
              <TouchableOpacity style={styles.orderCard} onPress={() => onOpenOrder(item.id)}>
                <View style={{ flex: 1 }}>
                  <Text style={styles.orderNum}>Orden #{item.numero_orden}</Text>
                  <Text style={styles.stationName}>
                    {item.gasolinera?.nombre || 'Gasolinera por definir'}
                  </Text>
                </View>
                <View style={[styles.badge, { backgroundColor: b.bg }]}>
                  <Text style={[styles.badgeText, { color: b.fg }]}>
                    {etiquetaEstado(item.estado)}
                  </Text>
                </View>
              </TouchableOpacity>
            );
          }}
          ListEmptyComponent={
            !refreshing ? (
              <View style={styles.conductorEmpty}>
                <Text style={styles.conductorHeroTitle}>Aquí se mostrarán tus órdenes</Text>
                <Text style={styles.conductorHeroSub}>No tienes órdenes activas en este momento. Cuando tengas solicitudes aprobadas o autorizadas para retirar combustible aparecerán aquí.</Text>
              </View>
            ) : undefined
          }
        />

        <TouchableOpacity style={styles.fab} onPress={onOpenNuevaSolicitud} activeOpacity={0.85}>
          <AppIcon name="add" size={20} color={colors.blanco} />
          <Text style={styles.fabLabel}>Nueva solicitud</Text>
        </TouchableOpacity>
      </View>
    );
  }

  const abiertas = conteosOrdenes.abiertas;
  const completadas = conteosOrdenes.completadas;
  const vencidas = conteosOrdenes.vencidas;

  const proxima = ordenes
    .filter((o) => esOrdenAbierta(o.estado) && o.vence_apertura)
    .sort(
      (a, b) =>
        parseFechaIso(a.vence_apertura).getTime() - parseFechaIso(b.vence_apertura).getTime()
    )[0];

  const minutosRestantes = proxima
    ? Math.max(
        0,
        Math.floor((parseFechaIso(proxima.vence_apertura).getTime() - Date.now()) / 60000)
      )
    : 0;

  const serieHistorial = historialPrecios.map((semana) => ({
    etiqueta: semana.vigente_desde ? formatearFechaIsoShort(semana.vigente_desde) : '',
    valor: Number(semana[combustibleHistorial]),
  })).filter((semana) => Number.isFinite(semana.valor));
  const valoresHistorial = serieHistorial.map((semana) => semana.valor);
  const minimoHistorial = valoresHistorial.length ? Math.min(...valoresHistorial) : 0;
  const maximoHistorial = valoresHistorial.length ? Math.max(...valoresHistorial) : 0;
  const actualHistorial = valoresHistorial[valoresHistorial.length - 1] || 0;
  const combustibleTitulo = combustibleHistorial === 'diesel' ? 'Diésel' : combustibleHistorial === 'super' ? 'Súper' : 'Regular';
  const preciosActuales = ['regular', 'super', 'diesel'].map((tipo) => ({
    tipo,
    row: preciosCombustible.find((p) => (p.combustible || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '') === tipo),
  }));

  const fechaHoy = new Date()
    .toLocaleDateString('es-HN', {
      weekday: 'long',
      day: '2-digit',
      month: 'short',
      year: 'numeric',
    })
    .toUpperCase();

  return (
    <View style={styles.flex}>
      <View style={styles.topHeader}>
        <View style={{ flex: 1 }}>
          <Text style={styles.topHeaderTitle}>Inicio</Text>
          <Text style={styles.rolSubtitle}>{esAdmin ? 'Administrador' : 'Supervisor'}</Text>
        </View>
        <TouchableOpacity onPress={() => setScreen('notificaciones')} style={styles.iconBtn}>
          <AppIcon name="bell" size={20} color={colors.blanco} />
          {unreadCount > 0 && (
            <View style={styles.bellBadge}>
              <Text style={styles.bellBadgeText}>
                {unreadCount > 99 ? '99+' : unreadCount}
              </Text>
            </View>
          )}
        </TouchableOpacity>
      </View>

      <ScrollView
        contentContainerStyle={{ padding: 20, paddingBottom: 32 }}
        refreshControl={<RefreshControl refreshing={refreshing} onRefresh={cargarDatos} />}
      >
        <Text style={styles.fechaText}>{fechaHoy}</Text>
        <Text style={styles.saludoText}>Buen día, {user?.nombre || ''}</Text>

        <View style={styles.card}>
          <View style={{ flexDirection: 'row', alignItems: 'center' }}>
            <Text style={styles.bigCount}>{pendientesCount}</Text>
            <View style={{ flex: 1, marginLeft: 16 }}>
              <Text style={styles.cardTitle}>Solicitudes pendientes</Text>
              <Text style={styles.cardSub}>Esperan asignación de monto</Text>
            </View>
          </View>
          <TouchableOpacity style={styles.btnTonalFull} onPress={() => setScreen('solicitudes')}>
            <Text style={styles.btnTonalText}>
              {esAdmin ? 'Asignar montos  →' : 'Ver solicitudes'}
            </Text>
          </TouchableOpacity>
        </View>

        <View style={styles.kpiRow}>
          <TouchableOpacity accessibilityRole="button" accessibilityLabel={`Ver ${abiertas} órdenes abiertas`} style={styles.kpiCard} onPress={() => onOpenOrdersStatus('abierta,abierta_tarde')}>
            <Text style={[styles.kpiNum, { color: colors.abierta }]}>{abiertas}</Text>
            <Text style={styles.kpiLabel}>ABIERTA</Text>
          </TouchableOpacity>
          <TouchableOpacity accessibilityRole="button" accessibilityLabel={`Ver ${completadas} órdenes completadas`} style={styles.kpiCard} onPress={() => onOpenOrdersStatus('completada,completada_tarde')}>
            <Text style={[styles.kpiNum, { color: colors.completada }]}>{completadas}</Text>
            <Text style={styles.kpiLabel}>COMPLETADA</Text>
          </TouchableOpacity>
          <TouchableOpacity accessibilityRole="button" accessibilityLabel={`Ver ${vencidas} órdenes vencidas`} style={styles.kpiCard} onPress={() => onOpenOrdersStatus('vencida')}>
            <Text style={[styles.kpiNum, { color: colors.vencida }]}>{vencidas}</Text>
            <Text style={styles.kpiLabel}>VENCIDA</Text>
          </TouchableOpacity>
        </View>

        {preciosCombustible.length > 0 && (
          <TouchableOpacity style={styles.pricesCard} onPress={() => setHistorialVisible(true)}>
            <Text style={styles.pricesTitle}>Precios de combustible hoy</Text>
            <View style={styles.pricesRow}>
              {preciosActuales.map(({ tipo, row }) => (
                <View key={tipo} style={styles.priceItem}>
                  <Text style={styles.priceLabel}>{tipo === 'super' ? 'Súper' : tipo === 'diesel' ? 'Diésel' : 'Regular'}</Text>
                  <Text style={styles.priceValue}>{row ? `L ${Number(row.precio).toFixed(2)}` : '—'}</Text>
                  {!!row?.vigente_desde && <Text style={styles.priceDate}>Desde {formatearFechaIsoShort(row.vigente_desde)}</Text>}
                </View>
              ))}
            </View>
          </TouchableOpacity>
        )}

        <Text style={styles.sectionCaption}>Órdenes del día · vigencia de 15 min</Text>

        {proxima && (
          <View style={styles.warningCard}>
            <View style={{ flexDirection: 'row', alignItems: 'center' }}>
              <Text style={[styles.cardTitle, { flex: 1 }]}>{proxima.numero_orden}</Text>
              <View style={[styles.badge, { backgroundColor: colors.abiertaFondo }]}>
                <Text style={[styles.badgeText, { color: colors.abierta }]}>
                  {etiquetaEstado(proxima.estado)}
                </Text>
              </View>
            </View>
            <Text style={styles.warningDetail}>
              {proxima.gasolinera?.nombre || ''} · Vence a las{' '}
              {formatoLegible(proxima.vence_apertura)}
            </Text>
            <View style={{ flexDirection: 'row', alignItems: 'center', marginTop: 12 }}>
              <Text style={styles.warningMin}>Quedan {minutosRestantes} min</Text>
              <TouchableOpacity onPress={() => onOpenOrder(proxima.id)}>
                <Text style={styles.verOrdenLink}>Ver orden →</Text>
              </TouchableOpacity>
            </View>
          </View>
        )}

        <Text style={styles.sectionTitle}>Accesos rápidos</Text>

        <View style={styles.quickRow}>
          <TouchableOpacity
            style={styles.quickTonalBtn}
            onPress={() => setScreen('reportes')}
          >
            <Text style={styles.btnTonalText}>Reportes</Text>
          </TouchableOpacity>
          <TouchableOpacity
            style={styles.quickTonalBtn}
            onPress={() => setScreen('catalogos')}
          >
            <Text style={styles.btnTonalText}>Catálogos</Text>
          </TouchableOpacity>
        </View>
      </ScrollView>

      <Modal visible={historialVisible} transparent animationType="slide" onRequestClose={() => setHistorialVisible(false)}>
        <View style={styles.priceModalOverlay}>
          <View style={styles.priceSheet}>
            <View style={styles.sheetHandle} />
            <Text style={styles.priceSheetTitle}>Evolución del precio por galón</Text>
            <Text style={styles.priceSheetSub}>Precio semanal por galón, en lempiras</Text>
            <View style={styles.fuelToggleRow}>
              {([
                ['regular', 'Regular'], ['super', 'Súper'], ['diesel', 'Diésel'],
              ] as const).map(([fuel, label]) => (
                <TouchableOpacity key={fuel} onPress={() => setCombustibleHistorial(fuel)}
                  style={[styles.fuelToggle, combustibleHistorial === fuel && styles.fuelToggleActive]}>
                  <Text style={[styles.fuelToggleText, combustibleHistorial === fuel && styles.fuelToggleTextActive]}>{label}</Text>
                </TouchableOpacity>
              ))}
            </View>
            <Svg width="100%" height={220} viewBox="0 0 340 220" preserveAspectRatio="xMidYMid meet">
              <Line x1="8" y1="192" x2="332" y2="192" stroke={colors.borde} strokeWidth="1" />
              {serieHistorial.map((week, index) => {
                const slot = 324 / Math.max(serieHistorial.length, 1);
                const barHeight = maximoHistorial > 0 ? Math.max(2, (week.valor / maximoHistorial) * 148) : 2;
                const x = 8 + slot * index + slot * 0.2;
                return (
                  <React.Fragment key={`${week.etiqueta}-${index}`}>
                    <SvgText x={x + slot * 0.3} y={Math.max(16, 190 - barHeight - 5)} fontSize="8" fill={colors.textoPrincipal} textAnchor="middle">{week.valor.toFixed(2)}</SvgText>
                    <Rect x={x} y={190 - barHeight} width={slot * 0.6} height={barHeight} rx="3" fill={colors.marca} />
                    <SvgText x={x + slot * 0.3} y="211" fontSize="8" fill={colors.textoSecundario} textAnchor="middle">{week.etiqueta}</SvgText>
                  </React.Fragment>
                );
              })}
            </Svg>
            {valoresHistorial.length > 0 && (
              <>
                <Text style={styles.priceRangeText}>Mínimo L. {minimoHistorial.toFixed(2)} · Máximo L. {maximoHistorial.toFixed(2)} · Actual L. {actualHistorial.toFixed(2)}</Text>
                <View style={styles.priceStatsRow}>
                  <Text style={styles.priceStat}>Mínimo{'\n'}L. {minimoHistorial.toFixed(2)}</Text>
                  <Text style={styles.priceStat}>Máximo{'\n'}L. {maximoHistorial.toFixed(2)}</Text>
                  <Text style={styles.priceStat}>Actual{'\n'}L. {actualHistorial.toFixed(2)}</Text>
                </View>
                {Math.abs(maximoHistorial - minimoHistorial) < 0.005 && <Text style={styles.priceNoChange}>El precio no ha variado en este periodo</Text>}
              </>
            )}
            <Text style={styles.priceSheetSub}>{combustibleTitulo}</Text>
            <TouchableOpacity style={styles.priceClose} onPress={() => setHistorialVisible(false)}><Text style={styles.priceCloseText}>Cerrar</Text></TouchableOpacity>
          </View>
        </View>
      </Modal>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, backgroundColor: colors.fondo },
  topHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: colors.marca,
    paddingHorizontal: 16,
    paddingVertical: 14,
  },
  topHeaderTitle: { fontSize: 18, fontWeight: '700', color: colors.blanco },
  rolSubtitle: { fontSize: 11, fontWeight: '700', color: colors.marcaClaro },
  iconBtn: { width: 40, height: 40, justifyContent: 'center', alignItems: 'center' },
  bellBadge: {
    position: 'absolute',
    top: 2,
    right: 2,
    backgroundColor: colors.vencida,
    borderRadius: 10,
    minWidth: 18,
    height: 18,
    paddingHorizontal: 4,
    justifyContent: 'center',
    alignItems: 'center',
  },
  bellBadgeText: { color: colors.blanco, fontSize: 10, fontWeight: '700' },
  fechaText: {
    fontSize: 12,
    fontWeight: '700',
    color: colors.textoSecundario,
    letterSpacing: 0.5,
  },
  saludoText: { fontSize: 22, fontWeight: '700', color: colors.textoPrincipal, marginTop: 4 },
  card: {
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 16,
    borderWidth: 1,
    borderColor: colors.borde,
    marginTop: 16,
  },
  bigCount: { fontSize: 36, fontWeight: '700', color: colors.marca },
  cardTitle: { fontSize: 15, fontWeight: '700', color: colors.textoPrincipal },
  cardSub: { fontSize: 12, color: colors.textoSecundario, marginTop: 2 },
  btnTonalFull: {
    backgroundColor: colors.marcaClaro,
    height: 44,
    borderRadius: 12,
    justifyContent: 'center',
    alignItems: 'center',
    marginTop: 12,
  },
  btnTonalText: { color: colors.marcaOscuro, fontSize: 14, fontWeight: '700' },
  kpiRow: { flexDirection: 'row', gap: 8, marginTop: 16 },
  kpiCard: {
    flex: 1,
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 12,
    borderWidth: 1,
    borderColor: colors.borde,
  },
  kpiNum: { fontSize: 22, fontWeight: '700' },
  kpiLabel: { fontSize: 11, color: colors.textoSecundario, marginTop: 2 },
  sectionCaption: { fontSize: 12, color: colors.textoSecundario, marginTop: 20 },
  warningCard: {
    backgroundColor: colors.advertenciaFondo,
    borderRadius: 16,
    padding: 16,
    marginTop: 8,
  },
  warningDetail: { fontSize: 13, color: colors.advertenciaTextoSecundario, marginTop: 8 },
  warningMin: { flex: 1, fontSize: 14, fontWeight: '700', color: colors.advertenciaTexto },
  verOrdenLink: { fontSize: 14, fontWeight: '700', color: colors.marca },
  sectionTitle: { fontSize: 16, fontWeight: '700', color: colors.textoPrincipal, marginTop: 20 },
  quickRow: { flexDirection: 'row', gap: 8, marginTop: 10 },
  quickTonalBtn: {
    flex: 1,
    height: 56,
    backgroundColor: colors.marcaClaro,
    borderRadius: 16,
    justifyContent: 'center',
    alignItems: 'center',
  },
  orderCard: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 16,
    borderWidth: 1,
    borderColor: colors.borde,
    marginBottom: 10,
  },
  conductorHero: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: colors.blanco,
    borderRadius: 20,
    padding: 16,
    borderWidth: 1,
    borderColor: colors.borde,
    marginBottom: 16,
  },
  conductorLogo: { width: 96, height: 64, marginRight: 16 },
  conductorHeroTitle: { fontSize: 22, fontWeight: '700', color: colors.textoPrincipal },
  conductorHeroSub: { fontSize: 13, color: colors.textoSecundario, marginTop: 4 },
  conductorEmpty: { backgroundColor: colors.blanco, borderRadius: 20, padding: 18, borderWidth: 1, borderColor: colors.borde, marginTop: 10 },
  pricesCard: { backgroundColor: colors.blanco, borderRadius: 20, padding: 16, borderWidth: 1, borderColor: colors.borde, marginTop: 16 },
  pricesTitle: { fontSize: 15, fontWeight: '700', color: colors.textoPrincipal, marginBottom: 12 },
  pricesRow: { flexDirection: 'row', gap: 8 },
  priceItem: { flex: 1, minWidth: 0, backgroundColor: colors.superficieTonal, borderRadius: 12, padding: 9 },
  priceLabel: { fontSize: 11, color: colors.textoSecundario, fontWeight: '600' },
  priceValue: { fontSize: 14, color: colors.marcaOscuro, fontWeight: '700', marginTop: 4 },
  priceDate: { fontSize: 9, color: colors.textoSecundario, marginTop: 3 },
  priceModalOverlay: { flex: 1, backgroundColor: 'rgba(0,0,0,0.45)', justifyContent: 'flex-end' },
  priceSheet: { backgroundColor: colors.blanco, borderTopLeftRadius: 28, borderTopRightRadius: 28, paddingHorizontal: 20, paddingTop: 10, paddingBottom: 30 },
  sheetHandle: { alignSelf: 'center', width: 40, height: 4, borderRadius: 2, backgroundColor: colors.borde, marginBottom: 16 },
  priceSheetTitle: { fontSize: 20, fontWeight: '700', color: colors.textoPrincipal },
  priceSheetSub: { fontSize: 13, color: colors.textoSecundario, marginTop: 4 },
  fuelToggleRow: { flexDirection: 'row', gap: 8, marginTop: 16 },
  fuelToggle: { flex: 1, alignItems: 'center', borderRadius: 14, borderWidth: 1, borderColor: colors.borde, paddingVertical: 10 },
  fuelToggleActive: { backgroundColor: colors.marcaClaro, borderColor: colors.marca },
  fuelToggleText: { fontSize: 12, color: colors.textoSecundario, fontWeight: '600' },
  fuelToggleTextActive: { color: colors.marcaOscuro, fontWeight: '700' },
  priceRangeText: { fontSize: 12, color: colors.textoPrincipal, textAlign: 'center', marginTop: 8 },
  priceStatsRow: { flexDirection: 'row', justifyContent: 'space-around', marginTop: 14 },
  priceStat: { fontSize: 12, color: colors.textoSecundario, textAlign: 'center', lineHeight: 18 },
  priceNoChange: { color: colors.marcaOscuro, backgroundColor: colors.marcaClaro, textAlign: 'center', borderRadius: 12, padding: 10, marginTop: 12 },
  priceClose: { marginTop: 18, padding: 12, alignItems: 'center', borderRadius: 16, backgroundColor: colors.marca },
  priceCloseText: { color: colors.blanco, fontWeight: '700' },
  orderNum: { fontSize: 16, fontWeight: '700', color: colors.textoPrincipal },
  stationName: { fontSize: 13, color: colors.textoSecundario, marginTop: 2 },
  badge: { paddingHorizontal: 10, paddingVertical: 5, borderRadius: 12 },
  badgeText: { fontSize: 11, fontWeight: '700' },
  emptyText: { textAlign: 'center', color: colors.textoSecundario, marginTop: 80, fontSize: 14 },
  fab: {
    position: 'absolute',
    right: 20,
    bottom: 20,
    minWidth: 56,
    height: 56,
    borderRadius: 28,
    backgroundColor: colors.marca,
    flexDirection: 'row',
    gap: 8,
    paddingHorizontal: 18,
    justifyContent: 'center',
    alignItems: 'center',
    shadowColor: '#000',
    shadowOpacity: 0.25,
    shadowRadius: 6,
    shadowOffset: { width: 0, height: 3 },
    elevation: 6,
  },
  fabLabel: { color: colors.blanco, fontSize: 14, fontWeight: '700' },
});
