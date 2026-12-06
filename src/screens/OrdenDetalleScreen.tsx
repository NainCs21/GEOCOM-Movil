import React, { useState, useEffect } from 'react';
import { fetchAutenticado } from '../api/apiClient';
import {
  View,
  Text,
  ScrollView,
  TouchableOpacity,
  StyleSheet,
  ActivityIndicator,
  Alert,
  Image,
  Modal,
  TextInput,
  Share,
  KeyboardAvoidingView,
  Platform,
} from 'react-native';
import * as ImageManipulator from 'expo-image-manipulator';
// @ts-ignore
import * as FileSystem from 'expo-file-system/legacy';
import { API_URL } from '../api/config';
import { colors } from '../theme/colors';
import { formatoLegible, normalizarUrlApi, parseFechaIso } from '../utils/fechas';
import { generarYCompartirFacturaPdf } from '../utils/facturaPdf';
import AppIcon from '../components/AppIcon';
import { formatearLempiras } from '../utils/formatoMoneda';
import { esOrdenAbierta } from '../utils/estadoOrden';

interface Props {
  ordenId: number;
  ordenData?: any;
  token: string;
  user: any;
  onBack: () => void;
  onOpenQr: () => void;
  onAbrirInstruccion?: (detalleId: number, tipo: string) => void;
  fotoCapturadaPendiente?: any | null;
  limpiarFotoCapturada?: () => void;
}

export default function OrdenDetalleScreen({
  ordenId,
  ordenData,
  token,
  user,
  onBack,
  onOpenQr,
  onAbrirInstruccion,
  fotoCapturadaPendiente,
  limpiarFotoCapturada,
}: Props) {
  const [orden, setOrden] = useState<any | null>(ordenData || null);
  const [loading, setLoading] = useState(false);
  const [actionLoading, setActionLoading] = useState(false);
  const [generandoPdf, setGenerandoPdf] = useState(false);
  const [minutosRestantes, setMinutosRestantes] = useState<string>('--:--');
  const [fotosLocales, setFotosLocales] = useState<Record<string, string>>({});

  const [fotoModalVisible, setFotoModalVisible] = useState(false);
  const [fotoTargetSeleccionada, setFotoTargetSeleccionada] = useState<string | null>(null);
  const [descargando, setDescargando] = useState(false);

  const [justifModalVisible, setJustifModalVisible] = useState(false);
  const [justifTexto, setJustifTexto] = useState('');
  const [justifError, setJustifError] = useState<string | null>(null);
  const [justifGuardadaSesion, setJustifGuardadaSesion] = useState('');
  const [pendienteCaptura, setPendienteCaptura] = useState<{
    detalleId: number;
    tipo: string;
  } | null>(null);

  const [rehabModalVisible, setRehabModalVisible] = useState(false);
  const [horasRehab, setHorasRehab] = useState('2');
  const [rehabError, setRehabError] = useState<string | null>(null);

  const fetchOrden = async () => {
    setLoading(true);
    try {
      const res = await fetchAutenticado(`${API_URL}/ordenes/${ordenId}`, {
        headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
      });
      if (res.status === 404 && orden) {
        setOrden((current: any) => current ? { ...current, estado: 'vencida' } : current);
        return;
      }
      const data = await res.json();
      setOrden(data);
    } catch (e: any) {
      Alert.alert('Error', 'No se pudo cargar la orden: ' + e.message);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (ordenData && ordenData.id === ordenId && ordenData.detalles) {
      setOrden(ordenData);
    } else {
      fetchOrden();
    }
  }, [ordenId, ordenData]);

  useEffect(() => {
    if (orden?.vence_apertura && esOrdenAbierta(orden.estado)) {
      const interval = setInterval(() => {
        const vence = parseFechaIso(orden.vence_apertura).getTime();
        const diff = vence - Date.now();
        if (diff <= 0) {
          setMinutosRestantes('Tiempo agotado');
          setOrden((current: any) => current ? { ...current, estado: 'vencida' } : current);
          clearInterval(interval);
          fetchOrden();
        } else {
          const m = Math.floor(diff / 60000);
          const s = Math.floor((diff % 60000) / 1000);
          setMinutosRestantes(
            `${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')} restantes`
          );
        }
      }, 1000);
      return () => clearInterval(interval);
    }
  }, [orden]);

  useEffect(() => {
    if (fotoCapturadaPendiente && pendienteCaptura) {
      const justifAEnviar = justifTexto.trim() || justifGuardadaSesion.trim() || null;
      subirFotoRecibida(
        fotoCapturadaPendiente,
        pendienteCaptura.detalleId,
        pendienteCaptura.tipo,
        justifAEnviar
      );
    }
  }, [fotoCapturadaPendiente]);

  const exportarFacturaPdf = async () => {
    if (!orden || generandoPdf) return;
    setGenerandoPdf(true);
    try {
      await generarYCompartirFacturaPdf(orden, user?.name);
    } catch (e: any) {
      Alert.alert('Error', 'No se pudo generar la factura en PDF: ' + e.message);
    } finally {
      setGenerandoPdf(false);
    }
  };

  const iniciarCaptura = (detalleId: number, tipoFoto: string) => {
    setPendienteCaptura({ detalleId, tipo: tipoFoto });
    if (orden?.estado === 'abierta_tarde') {
      const previa = orden?.justificacion || orden?.justificacion_tardanza || justifGuardadaSesion;
      if (previa && previa.trim()) {
        setJustifTexto(previa.trim());
        if (onAbrirInstruccion) {
          onAbrirInstruccion(detalleId, tipoFoto);
        }
      } else {
        setJustifTexto('');
        setJustifError(null);
        setJustifModalVisible(true);
      }
    } else {
      setJustifTexto('');
      if (onAbrirInstruccion) {
        onAbrirInstruccion(detalleId, tipoFoto);
      }
    }
  };

  const subirFotoRecibida = async (
    fotoOriginal: any,
    detalleId: number,
    tipoFoto: string,
    justificacion: string | null
  ) => {
    if (limpiarFotoCapturada) limpiarFotoCapturada();
    setActionLoading(true);

    let uriParaSubir = fotoOriginal.uri;
    try {
      const maxSide = Math.max(fotoOriginal.width || 0, fotoOriginal.height || 0);
      const actions =
        maxSide > 1600
          ? [
              {
                resize:
                  (fotoOriginal.width || 0) >= (fotoOriginal.height || 0)
                    ? { width: 1600 }
                    : { height: 1600 },
              },
            ]
          : [];
      const manipResult = await ImageManipulator.manipulateAsync(fotoOriginal.uri, actions, {
        compress: 0.75,
        format: ImageManipulator.SaveFormat.JPEG,
      });
      uriParaSubir = manipResult.uri;
    } catch {
      uriParaSubir = fotoOriginal.uri;
    }

    const parameters: Record<string, string> = { tipo: tipoFoto };
    if (justificacion && justificacion.trim()) {
      parameters.justificacion = justificacion.trim();
      setJustifGuardadaSesion(justificacion.trim());
    }

    try {
      const uploadResponse = await FileSystem.uploadAsync(
        `${API_URL}/detalle-ordenes/${detalleId}/evidencia`,
        uriParaSubir,
        {
          httpMethod: 'POST',
          uploadType: ((FileSystem as any).FileSystemUploadType?.MULTIPART ?? 1) as any,
          fieldName: 'foto',
          parameters,
          headers: {
            Accept: 'application/json',
            Authorization: `Bearer ${token}`,
          },
        }
      );

      const json = JSON.parse(uploadResponse.body);

      if (uploadResponse.status === 422) {
        const msg = json.mensaje || json.message || '';
        if (msg.toLowerCase().includes('ya fue subido')) {
          await fetchOrden();
          setPendienteCaptura(null);
          return;
        }
      }

      if (uploadResponse.status < 200 || uploadResponse.status >= 300) {
        throw new Error(
          json.mensaje || json.message || `Error del servidor (${uploadResponse.status})`
        );
      }

      setFotosLocales((prev) => ({
        ...prev,
        [`${detalleId}_${tipoFoto}`]: uriParaSubir,
      }));

      Alert.alert('Éxito', '¡Evidencia subida con éxito!');

      if (json.id) {
        setOrden(json);
      } else {
        await fetchOrden();
      }
      setPendienteCaptura(null);
    } catch (err: any) {
      Alert.alert('Error al subir evidencia', err.message);
      setPendienteCaptura(null);
    } finally {
      setActionLoading(false);
    }
  };

  const descargarFoto = async (urlEvidencia: string) => {
    const urlNorm = normalizarUrlApi(urlEvidencia);
    setDescargando(true);
    try {
      const destino = `${FileSystem.cacheDirectory}evidencia_${Date.now()}.jpg`;
      const res = await FileSystem.downloadAsync(urlNorm, destino, {
        headers: { Authorization: `Bearer ${token}` },
      });
      await Share.share({ url: res.uri });
    } catch (e: any) {
      Alert.alert('Error', 'No se pudo exportar la fotografía: ' + e.message);
    } finally {
      setDescargando(false);
    }
  };

  const abrirModalRehabilitar = () => {
    setHorasRehab('2');
    setRehabError(null);
    setRehabModalVisible(true);
  };

  const confirmarRehabilitarOrden = async () => {
    const horas = parseInt(horasRehab, 10);
    if (isNaN(horas) || horas < 1 || horas > 3) {
      setRehabError('Indica entre 1 y 3 horas de vigencia.');
      return;
    }

    setRehabError(null);
    setActionLoading(true);
    try {
      const res = await fetchAutenticado(`${API_URL}/ordenes/${orden.id}/rehabilitar`, {
        method: 'POST',
        headers: {
          Accept: 'application/json',
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({ horas_vigencia: horas }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.mensaje || data.message || 'No se pudo rehabilitar la orden.');
      }
      setRehabModalVisible(false);
      Alert.alert('Éxito', `Orden rehabilitada por ${horas} hora(s).`);
      if (data.id) {
        setOrden(data);
      } else {
        fetchOrden();
      }
    } catch (e: any) {
      setRehabError(e.message);
    } finally {
      setActionLoading(false);
    }
  };

  if (loading || !orden) {
    return (
      <View style={styles.center}>
        <ActivityIndicator size="large" color={colors.marca} />
      </View>
    );
  }

  const isConductor = user?.rol === 'conductor';
  const isAdmin = user?.rol === 'admin';
  const puedeGenerarFactura = !isConductor;
  const isPendiente = orden.estado === 'pendiente';
  const isVencida = orden.estado === 'vencida';
  const isRehabilitada = orden.estado === 'abierta_tarde';
  const isTarde = orden.estado === 'completada_tarde';
  const isCompletada = orden.estado === 'completada' || isTarde;

  const lineas = orden.detalles || [];
  const montoTotal = lineas.reduce((acc: number, l: any) => acc + (parseFloat(l.monto) || 0), 0);

  let totalRequeridas = 0;
  let totalSubidas = 0;
  lineas.forEach((l: any) => {
    const reqs = ['bomba', 'tablero', 'tanque', 'factura'];
    const tiposSubidos = new Set((l.evidencias || []).map((e: any) => e.tipo));
    reqs.forEach((r) => {
      totalRequeridas += 1;
      if (tiposSubidos.has(r) || fotosLocales[`${l.id}_${r}`]) {
        totalSubidas += 1;
      }
    });
  });

  const todasLineasCompletas = totalRequeridas > 0 && totalSubidas === totalRequeridas;
  const evidenciasFaltantesCount = Math.max(0, totalRequeridas - totalSubidas);

  const isOpen =
    esOrdenAbierta(orden.estado) && !todasLineasCompletas && minutosRestantes !== 'Tiempo agotado';

  const badgeStyle = () => {
    switch (orden.estado) {
      case 'pendiente':
        return { bg: colors.pendienteFondo, text: colors.pendiente, label: 'PENDIENTE' };
      case 'abierta':
        return { bg: colors.abiertaFondo, text: colors.abierta, label: 'ABIERTA' };
      case 'completada':
        return { bg: colors.completadaFondo, text: colors.completada, label: 'COMPLETADA' };
      case 'vencida':
        return { bg: colors.vencidaFondo, text: colors.vencida, label: 'VENCIDA' };
      case 'abierta_tarde':
        return { bg: colors.abiertaFondo, text: colors.marca, label: 'ABIERTA TARDE' };
      case 'completada_tarde':
        return { bg: colors.vencidaFondo, text: colors.vencida, label: 'COMPLETADA TARDE' };
      default:
        return {
          bg: colors.pendienteFondo,
          text: colors.pendiente,
          label: (orden.estado || '').toUpperCase(),
        };
    }
  };

  const badge = badgeStyle();
  const justificacionVisible =
    orden.justificacion || orden.justificacion_tardanza ||
    lineas.find((l: any) => l.justificacion_tardanza)?.justificacion_tardanza ||
    null;

  return (
    <View style={styles.flex}>
      <View style={styles.topHeader}>
        <View style={{ flexDirection: 'row', alignItems: 'center' }}>
          <TouchableOpacity onPress={onBack} style={styles.backBtn}>
            <Text style={{ fontSize: 22, color: colors.blanco }}>←</Text>
          </TouchableOpacity>
          <Text style={styles.topHeaderTitle}>Detalle de la orden</Text>
        </View>

        {puedeGenerarFactura && (
          <TouchableOpacity
            onPress={exportarFacturaPdf}
            disabled={generandoPdf}
            style={[styles.btnPdf, generandoPdf && { opacity: 0.5 }]}
          >
            <Text style={styles.btnPdfText}>
              {generandoPdf ? 'Generando...' : 'Factura PDF'}
            </Text>
          </TouchableOpacity>
        )}
      </View>

      <ScrollView contentContainerStyle={styles.container}>
        <Text style={styles.orderNumber}>Orden #{orden.numero_orden}</Text>
        <View style={[styles.badge, { backgroundColor: badge.bg }]}>
          <Text style={[styles.badgeText, { color: badge.text }]}>{badge.label}</Text>
        </View>

        {actionLoading && (
          <View style={styles.uploadingBanner}>
            <ActivityIndicator color={colors.marca} />
            <Text style={styles.uploadingText}>Procesando solicitud...</Text>
          </View>
        )}

        {isPendiente && isConductor && (
          <View style={styles.protectedCard}>
            <AppIcon name="lock" size={40} color={colors.marca} />
            <Text style={styles.protectedTitle}>Orden protegida</Text>
            <Text style={styles.protectedSubtitle}>
              El monto y la gasolinera se mostrarán únicamente después de validar el QR.
            </Text>
            <Text style={styles.protectedPlazo}>
              Retira antes de las {formatoLegible(orden.vence_asignacion)}
            </Text>
            <TouchableOpacity style={styles.btnPrimaryPill} onPress={onOpenQr}>
              <AppIcon name="camera" size={19} color={colors.blanco} />
              <Text style={styles.btnPrimaryPillText}>Escanear QR de gasolinera</Text>
            </TouchableOpacity>
          </View>
        )}

        {(!isPendiente || !isConductor) && (
          <>
            {isOpen && isConductor && (
              <View style={styles.warningCard}>
                <AppIcon name="timer" size={24} color={colors.advertenciaTexto} />
                <View style={{ flex: 1 }}>
                  <Text style={styles.warningTimer}>{minutosRestantes}</Text>
                  <Text style={styles.warningSub}>
                    {isRehabilitada
                      ? `Orden rehabilitada · sube las ${evidenciasFaltantesCount} evidencia(s) faltante(s)`
                      : 'Tiempo restante · máximo 15 min'}
                  </Text>
                  <Text style={styles.warningSub}>Al llegar a 00:00, la orden vence.</Text>
                </View>
              </View>
            )}

            {isVencida && evidenciasFaltantesCount > 0 && (
              <View style={styles.vencidaInfoCard}>
                <Text style={styles.vencidaInfoTitle}>
                  Evidencias faltantes: {evidenciasFaltantesCount} de {totalRequeridas}
                </Text>
                <Text style={styles.vencidaInfoSub}>
                  Las evidencias ya cargadas se conservan. Al rehabilitar, solo se solicitarán las pendientes.
                </Text>
              </View>
            )}

            {!!justificacionVisible && (
              <View style={styles.justifCard}>
                <Text style={styles.justifCardTitle}>Justificación de entrega tardía</Text>
                <Text style={styles.justifCardBody}>{justificacionVisible}</Text>
              </View>
            )}

            <View style={styles.infoRow}>
              <AppIcon name="pin" size={21} color={colors.marca} />
              <View style={{ flex: 1 }}>
                <Text style={styles.stationTitle}>{orden.gasolinera?.nombre || '—'}</Text>
                <Text style={styles.stationDir}>{orden.gasolinera?.direccion || ''}</Text>
              </View>
            </View>

            <View style={styles.totalBox}>
              <Text style={styles.totalLabel}>MONTO TOTAL AUTORIZADO</Text>
              <Text style={styles.totalNumber}>{formatearLempiras(montoTotal)}</Text>
              <Text style={styles.totalSub}>
                Distribuido en {lineas.length} línea(s) de combustible
              </Text>
            </View>

            <View style={styles.linesCard}>
              {lineas.map((linea: any, index: number) => {
                const esMgp = linea.tipo_destino === 'mgp' || !linea.vehiculo_id;
                const etiquetaDestino = !esMgp
                  ? linea.vehiculo?.placa || 'Vehículo'
                  : linea.descripcion_mgp || 'Planta generadora';

                const evidenciasMap: Record<string, any> = {};
                (linea.evidencias || []).forEach((ev: any) => {
                  evidenciasMap[ev.tipo] = ev;
                });

                const getTarget = (tipo: string): string | null => {
                  const raw = evidenciasMap[tipo]?.url || fotosLocales[`${linea.id}_${tipo}`] || null;
                  return raw ? normalizarUrlApi(raw) : null;
                };
                const fotosSubidasLinea = ['bomba', 'tablero', 'tanque', 'factura']
                  .filter((tipo) => evidenciasMap[tipo]?.url || fotosLocales[`${linea.id}_${tipo}`]).length;

                const filasEvidencia = [
                  { key: 'bomba', label: '1. Bomba dispensadora' },
                  {
                    key: 'tablero',
                    label: '2. Indicador de combustible',
                  },
                  { key: 'tanque', label: '3. Tanque de combustible' },
                  { key: 'factura', label: '4. Factura o recibo' },
                ];

                return (
                  <View
                    key={linea.id}
                    style={[
                      index > 0 && {
                        borderTopWidth: 1,
                        borderTopColor: colors.borde,
                        paddingTop: 14,
                        marginTop: 14,
                      },
                    ]}
                  >
                    <Text style={styles.lineaTitle}>
                      {etiquetaDestino} ({linea.tipo_combustible})
                    </Text>
                    <Text style={styles.lineaMonto}>
                      Monto autorizado: {formatearLempiras(linea.monto)}
                    </Text>
                    <Text style={styles.evidenciaProgreso}>{fotosSubidasLinea} de 4 fotos</Text>

                    {filasEvidencia.map((ev) => {
                      const targetUrl = getTarget(ev.key);
                      const subido = !!targetUrl;

                      return (
                        <View key={ev.key} style={styles.evidenciaRow}>
                          <Text style={styles.evidenciaLabel}>{ev.label}</Text>

                          {isConductor && isOpen && !subido ? (
                            <TouchableOpacity
                              style={styles.btnSubirFoto}
                              onPress={() => iniciarCaptura(linea.id, ev.key)}
                              disabled={actionLoading}
                            >
                              <Text style={styles.btnSubirFotoText}>
                                {isRehabilitada ? 'Subir faltante' : 'Subir foto'}
                              </Text>
                            </TouchableOpacity>
                          ) : (
                            <TouchableOpacity
                              disabled={!subido}
                              onPress={() => {
                                if (targetUrl) {
                                  setFotoTargetSeleccionada(targetUrl);
                                  setFotoModalVisible(true);
                                }
                              }}
                            >
                              <Text
                                style={[
                                  styles.fotoSubidaText,
                                  !subido && {
                                    color: isVencida ? colors.vencida : colors.textoSecundario,
                                  },
                                ]}
                              >
                                {subido
                                  ? 'Ver evidencia'
                                  : isVencida
                                  ? 'Faltante'
                                  : 'Sin evidencia'}
                              </Text>
                            </TouchableOpacity>
                          )}
                        </View>
                      );
                    })}
                  </View>
                );
              })}
            </View>
          </>
        )}

        {(isCompletada || todasLineasCompletas) && (
          <Text style={styles.mensajeFinal}>
            {isTarde ? 'Orden completada con entrega tardía.' : 'Orden completada. ¡Buen viaje!'}
          </Text>
        )}
        {isVencida && (
          <Text style={styles.mensajeFinal}>Esta orden venció. Genera una nueva solicitud.</Text>
        )}

        {isVencida && isAdmin && (
          <TouchableOpacity
            style={styles.btnRehabilitar}
            onPress={abrirModalRehabilitar}
            disabled={actionLoading}
          >
            <Text style={styles.btnPrimaryPillText}>Rehabilitar orden</Text>
          </TouchableOpacity>
        )}

        {puedeGenerarFactura && (
          <TouchableOpacity
            style={styles.btnFacturaSecundario}
            onPress={exportarFacturaPdf}
            disabled={generandoPdf}
          >
            {generandoPdf ? (
              <ActivityIndicator color={colors.marcaOscuro} />
            ) : (
              <Text style={styles.btnFacturaSecundarioText}>
                Descargar / Compartir Factura PDF
              </Text>
            )}
          </TouchableOpacity>
        )}
      </ScrollView>

      {/* Modal Rehabilitar Orden (solo con horas 1 a 3) */}
      <Modal visible={rehabModalVisible} transparent animationType="fade">
        <KeyboardAvoidingView
          style={styles.modalOverlay}
          behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
        >
          <View style={styles.modalContent}>
            <Text style={styles.modalTitle}>Rehabilitar orden</Text>
            <Text style={styles.rehabDesc}>
              La orden se abrirá de inmediato. El conductor podrá subir las evidencias que le falten sin escanear el QR, tendrá 15 minutos para hacerlo y deberá escribir la justificación de la entrega tardía.
            </Text>

            <View style={styles.horasChipsRow}>
              {['1', '2', '3'].map((h) => {
                const active = horasRehab === h;
                return (
                  <TouchableOpacity
                    key={h}
                    style={[styles.horaChip, active && styles.horaChipActive]}
                    onPress={() => setHorasRehab(h)}
                  >
                    <Text style={[styles.horaChipText, active && styles.horaChipTextActive]}>
                      {h} {h === '1' ? 'hora' : 'horas'}
                    </Text>
                  </TouchableOpacity>
                );
              })}
            </View>

            <TextInput
              style={styles.rehabInput}
              keyboardType="number-pad"
              placeholder="Horas de vigencia (1 a 3)"
              value={horasRehab}
              onChangeText={setHorasRehab}
              editable={!actionLoading}
            />

            {rehabError && <Text style={styles.errorInline}>{rehabError}</Text>}

            <View style={{ flexDirection: 'row', gap: 10, marginTop: 16 }}>
              <TouchableOpacity
                style={[styles.modalCloseBtn, { backgroundColor: colors.textoSecundario }]}
                onPress={() => setRehabModalVisible(false)}
                disabled={actionLoading}
              >
                <Text style={styles.modalCloseText}>Cancelar</Text>
              </TouchableOpacity>
              <TouchableOpacity
                style={styles.modalCloseBtn}
                onPress={confirmarRehabilitarOrden}
                disabled={actionLoading}
              >
                {actionLoading ? (
                  <ActivityIndicator color={colors.blanco} size="small" />
                ) : (
                  <Text style={styles.modalCloseText}>Rehabilitar</Text>
                )}
              </TouchableOpacity>
            </View>
          </View>
        </KeyboardAvoidingView>
      </Modal>

      {/* Modal Justificación de entrega tardía */}
      <Modal visible={justifModalVisible} transparent animationType="fade">
        <KeyboardAvoidingView
          style={styles.modalOverlay}
          behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
        >
          <View style={styles.modalContent}>
            <Text style={styles.modalTitle}>Justificación de entrega tardía</Text>
            <Text style={styles.rehabDesc}>Explica por qué la entrega se hizo tarde. Se guardará con la primera foto que subas.</Text>
            <TextInput
              style={styles.justifInput}
              placeholder="Ingresa el motivo por el cual se entrega tarde este pedido:"
              value={justifTexto}
              onChangeText={(value) => { setJustifTexto(value); setJustifError(null); }}
              multiline
              maxLength={500}
            />
            {justifError && <Text style={styles.errorInline}>{justifError}</Text>}
            <View style={{ flexDirection: 'row', gap: 10, marginTop: 14 }}>
              <TouchableOpacity
                style={[styles.modalCloseBtn, { backgroundColor: colors.textoSecundario }]}
                onPress={() => { setJustifModalVisible(false); setJustifError(null); }}
              >
                <Text style={styles.modalCloseText}>Cancelar</Text>
              </TouchableOpacity>
              <TouchableOpacity
                style={styles.modalCloseBtn}
                onPress={() => {
                  const justificacion = justifTexto.trim();
                  if (justificacion.length < 5) {
                    setJustifError(justificacion ? `Escribe al menos 5 caracteres (llevas ${justificacion.length}).` : 'Ingresa la justificación de la entrega tardía.');
                    return;
                  }
                  setJustifTexto(justificacion);
                  setJustifModalVisible(false);
                  if (pendienteCaptura && onAbrirInstruccion) {
                    onAbrirInstruccion(pendienteCaptura.detalleId, pendienteCaptura.tipo);
                  }
                }}
              >
                <Text style={styles.modalCloseText}>Continuar</Text>
              </TouchableOpacity>
            </View>
          </View>
        </KeyboardAvoidingView>
      </Modal>

      {/* Modal Visor y Descarga de Evidencia */}
      <Modal visible={fotoModalVisible} transparent animationType="fade">
        <View style={styles.modalOverlay}>
          <View style={styles.modalContent}>
            <Text style={styles.modalTitle}>Evidencia fotográfica</Text>
            {fotoTargetSeleccionada && (
              <Image
                source={{
                  uri: fotoTargetSeleccionada,
                  headers: fotoTargetSeleccionada.startsWith('http')
                    ? { Authorization: `Bearer ${token}` }
                    : undefined,
                }}
                style={styles.imagenEvidencia}
                resizeMode="contain"
              />
            )}

            {fotoTargetSeleccionada?.startsWith('http') && (
              <TouchableOpacity
                style={styles.btnDescargar}
                onPress={() => descargarFoto(fotoTargetSeleccionada)}
                disabled={descargando}
              >
                {descargando ? (
                  <ActivityIndicator color={colors.marcaOscuro} />
                ) : (
                  <Text style={styles.btnDescargarText}>Descargar / Exportar foto</Text>
                )}
              </TouchableOpacity>
            )}

            <TouchableOpacity
              style={styles.modalCloseBtn}
              onPress={() => setFotoModalVisible(false)}
            >
              <Text style={styles.modalCloseText}>Aceptar</Text>
            </TouchableOpacity>
          </View>
        </View>
      </Modal>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, backgroundColor: colors.fondo },
  center: { flex: 1, justifyContent: 'center', alignItems: 'center' },
  container: { padding: 20, paddingBottom: 40 },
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
  orderNumber: { fontSize: 20, fontWeight: '700', color: colors.textoPrincipal },
  badge: {
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 12,
    alignSelf: 'flex-start',
    marginTop: 8,
  },
  badgeText: { fontSize: 12, fontWeight: '700' },
  uploadingBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: colors.marcaClaro,
    borderRadius: 12,
    padding: 12,
    marginTop: 12,
    gap: 10,
  },
  uploadingText: { color: colors.marcaOscuro, fontWeight: '700', fontSize: 13 },
  protectedCard: {
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 24,
    alignItems: 'center',
    marginTop: 16,
    borderWidth: 1,
    borderColor: colors.borde,
  },
  protectedTitle: { fontSize: 18, fontWeight: '700', color: colors.textoPrincipal },
  protectedSubtitle: {
    fontSize: 13,
    color: colors.textoSecundario,
    textAlign: 'center',
    marginTop: 6,
  },
  protectedPlazo: { fontSize: 14, fontWeight: '700', color: colors.marca, marginTop: 16 },
  warningCard: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: colors.advertenciaFondo,
    borderRadius: 20,
    padding: 18,
    marginTop: 16,
  },
  warningTimer: { fontSize: 28, fontWeight: '700', color: colors.advertenciaTexto },
  warningSub: { fontSize: 12, color: colors.advertenciaTextoSecundario },
  vencidaInfoCard: {
    backgroundColor: colors.vencidaFondo,
    borderRadius: 14,
    padding: 14,
    marginTop: 14,
  },
  vencidaInfoTitle: { fontSize: 14, fontWeight: '700', color: colors.vencida },
  vencidaInfoSub: { fontSize: 12, color: colors.textoPrincipal, marginTop: 4 },
  justifCard: {
    backgroundColor: colors.marcaClaro,
    borderRadius: 14,
    padding: 14,
    marginTop: 14,
  },
  justifCardTitle: { fontSize: 12, fontWeight: '700', color: colors.marcaOscuro },
  justifCardBody: { fontSize: 14, color: colors.textoPrincipal, marginTop: 4 },
  infoRow: { flexDirection: 'row', alignItems: 'center', marginTop: 16 },
  stationTitle: { fontSize: 18, fontWeight: '700', color: colors.textoPrincipal },
  stationDir: { fontSize: 13, color: colors.textoSecundario },
  totalBox: { backgroundColor: colors.marcaClaro, padding: 20, borderRadius: 16, marginTop: 16 },
  totalLabel: { fontSize: 11, fontWeight: '700', color: colors.marcaOscuro },
  totalNumber: { fontSize: 32, fontWeight: '700', color: colors.textoPrincipal, marginTop: 2 },
  totalSub: { fontSize: 13, color: colors.textoSecundario },
  linesCard: {
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 18,
    borderWidth: 1,
    borderColor: colors.borde,
    marginTop: 16,
  },
  lineaTitle: { fontSize: 16, fontWeight: '700', color: colors.textoPrincipal },
  lineaMonto: { fontSize: 15, color: colors.textoSecundario, marginTop: 4, marginBottom: 12 },
  evidenciaProgreso: { color: colors.textoSecundario, fontSize: 12, marginBottom: 8 },
  evidenciaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 10,
  },
  evidenciaLabel: { fontSize: 13, color: colors.textoPrincipal, flex: 1, paddingRight: 8 },
  btnSubirFoto: {
    backgroundColor: colors.marca,
    paddingHorizontal: 14,
    height: 36,
    borderRadius: 18,
    justifyContent: 'center',
    alignItems: 'center',
  },
  btnSubirFotoText: { color: colors.blanco, fontSize: 12, fontWeight: '700' },
  fotoSubidaText: { color: colors.completada, fontSize: 12, fontWeight: '700' },
  noAplicaText: { color: colors.textoSecundario, fontSize: 12, fontWeight: '600' },
  mensajeFinal: {
    fontSize: 16,
    color: colors.textoSecundario,
    textAlign: 'center',
    marginTop: 16,
  },
  btnPrimaryPill: {
    backgroundColor: colors.marca,
    height: 52,
    borderRadius: 28,
    justifyContent: 'center',
    alignItems: 'center',
    width: '100%',
    marginTop: 16,
  },
  btnPrimaryPillText: { color: colors.blanco, fontWeight: '700', fontSize: 15 },
  btnRehabilitar: {
    backgroundColor: colors.marca,
    height: 52,
    borderRadius: 28,
    justifyContent: 'center',
    alignItems: 'center',
    marginTop: 16,
  },
  btnFacturaSecundario: {
    backgroundColor: colors.marcaClaro,
    borderWidth: 1,
    borderColor: colors.marca,
    height: 48,
    borderRadius: 24,
    justifyContent: 'center',
    alignItems: 'center',
    marginTop: 14,
  },
  btnFacturaSecundarioText: {
    color: colors.marcaOscuro,
    fontWeight: '700',
    fontSize: 14,
  },
  modalOverlay: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.6)',
    justifyContent: 'center',
    alignItems: 'center',
    padding: 20,
  },
  modalContent: {
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 20,
    width: '100%',
    alignItems: 'center',
  },
  modalTitle: { fontSize: 16, fontWeight: '700', color: colors.textoPrincipal, marginBottom: 10 },
  rehabDesc: {
    fontSize: 13,
    color: colors.textoSecundario,
    textAlign: 'center',
    marginBottom: 12,
  },
  horasChipsRow: {
    flexDirection: 'row',
    gap: 8,
    width: '100%',
    marginBottom: 10,
  },
  horaChip: {
    flex: 1,
    paddingVertical: 10,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colors.borde,
    alignItems: 'center',
    backgroundColor: colors.fondo,
  },
  horaChipActive: {
    backgroundColor: colors.marcaClaro,
    borderColor: colors.marca,
  },
  horaChipText: { fontSize: 13, fontWeight: '600', color: colors.textoSecundario },
  horaChipTextActive: { color: colors.marcaOscuro, fontWeight: '700' },
  rehabInput: {
    width: '100%',
    backgroundColor: colors.fondo,
    borderWidth: 1,
    borderColor: colors.borde,
    borderRadius: 10,
    padding: 12,
    fontSize: 15,
    color: colors.textoPrincipal,
  },
  errorInline: { color: colors.vencida, fontSize: 12, marginTop: 8, textAlign: 'center' },
  justifInput: {
    width: '100%',
    backgroundColor: colors.fondo,
    borderWidth: 1,
    borderColor: colors.borde,
    borderRadius: 10,
    padding: 12,
    minHeight: 70,
    textAlignVertical: 'top',
  },
  imagenEvidencia: { width: '100%', height: 280, borderRadius: 10, backgroundColor: '#eee' },
  btnDescargar: {
    marginTop: 14,
    backgroundColor: colors.marcaClaro,
    paddingHorizontal: 20,
    paddingVertical: 10,
    borderRadius: 20,
  },
  btnDescargarText: { color: colors.marcaOscuro, fontWeight: '700', fontSize: 13 },
  modalCloseBtn: {
    marginTop: 12,
    backgroundColor: colors.marca,
    paddingHorizontal: 24,
    paddingVertical: 10,
    borderRadius: 20,
  },
  modalCloseText: { color: colors.blanco, fontWeight: '700' },
});
