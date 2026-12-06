import React, { useState, useEffect, useMemo } from 'react';
import { fetchAutenticado } from '../api/apiClient';
import {
  View,
  Text,
  StyleSheet,
  FlatList,
  TouchableOpacity,
  Modal,
  TextInput,
  ActivityIndicator,
  Alert,
  KeyboardAvoidingView,
  ScrollView,
  Platform,
  Image,
  Switch,
} from 'react-native';
import { API_URL } from '../api/config';
import { colors } from '../theme/colors';
import * as ImagePicker from 'expo-image-picker';
import { normalizarUrlApi } from '../utils/fechas';

interface Props {
  token: string;
  user: any;
  onBack?: () => void;
}

type TabCatalogo = 'conductores' | 'vehiculos' | 'gasolineras';
type FiltroCombustible = 'todos' | 'gasolina' | 'diesel';
type FiltroEstado = 'todos' | 'activos' | 'inactivos';

export default function CatalogosScreen({ token, user, onBack }: Props) {
  const [tab, setTab] = useState<TabCatalogo>('conductores');
  const [items, setItems] = useState<any[]>([]);
  const [loading, setLoading] = useState(false);

  // Filtros de vehículos (igual que CatalogosFragment.kt)
  const [busquedaVehiculo, setBusquedaVehiculo] = useState('');
  const [filtroCombustible, setFiltroCombustible] = useState<FiltroCombustible>('todos');
  const [filtroEstado, setFiltroEstado] = useState<FiltroEstado>('todos');

  // Modal de creación / edición
  const [modalVisible, setModalVisible] = useState(false);
  const [editando, setEditando] = useState<any | null>(null);
  const [saving, setSaving] = useState(false);

  // Campos Conductor
  const [nombre, setNombre] = useState('');
  const [correo, setCorreo] = useState('');
  const [password, setPassword] = useState('');
  const [passwordConfirm, setPasswordConfirm] = useState('');
  const [telefono, setTelefono] = useState('');
  const [cargo, setCargo] = useState('');

  // Campos Vehículo
  const [placa, setPlaca] = useState('');
  const [marca, setMarca] = useState('');
  const [modelo, setModelo] = useState('');
  const [anio, setAnio] = useState('');
  const [rendimiento, setRendimiento] = useState('');
  const [fotoVehiculo, setFotoVehiculo] = useState<ImagePicker.ImagePickerAsset | null>(null);
  const [fotoVehiculoActual, setFotoVehiculoActual] = useState<string | null>(null);
  const [quitarFotoVehiculo, setQuitarFotoVehiculo] = useState(false);
  const [combustible, setCombustible] = useState<'Diesel' | 'Gasolina'>('Diesel');

  // Campos Gasolinera
  const [nombreGas, setNombreGas] = useState('');
  const [direccionGas, setDireccionGas] = useState('');
  const [codigoQr, setCodigoQr] = useState('');
  const [requiereQr, setRequiereQr] = useState(true);

  // Modal visor de QR
  const [qrModal, setQrModal] = useState<any | null>(null);

  const esAdmin = user?.rol === 'admin';

  const cargarDatos = async () => {
    setLoading(true);
    try {
      const endpoint = tab === 'vehiculos' ? `${API_URL}/vehiculos?estado=todos` : `${API_URL}/${tab}`;
      const res = await fetchAutenticado(endpoint, {
        headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
      });
      const json = await res.json();
      setItems(Array.isArray(json) ? json : json.data || []);
    } catch {
      setItems([]);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    cargarDatos();
  }, [tab, token]);

  const itemsFiltrados = useMemo(() => {
    const q = busquedaVehiculo.trim().toLowerCase();
    return items.filter((veh) => {
      const activo = veh.activo !== false;
      const matchEstado = filtroEstado === 'todos' || (filtroEstado === 'activos' ? activo : !activo);
      const texto = tab === 'conductores'
        ? `${veh.usuario?.name || ''} ${veh.usuario?.email || ''} ${veh.telefono || ''} ${veh.cargo || ''}`.toLowerCase()
        : tab === 'vehiculos'
        ? `${veh.placa || ''} ${veh.marca || ''} ${veh.modelo || ''} ${veh.anio || ''} ${veh.tipo_combustible || ''}`.toLowerCase()
        : `${veh.nombre || ''} ${veh.direccion || ''} ${veh.codigo_qr || ''}`.toLowerCase();
      const matchTexto = !q || texto.includes(q);
      if (tab !== 'vehiculos') return matchEstado && matchTexto;
      const comb = (veh.tipo_combustible || '').toLowerCase();
      const matchComb =
        filtroCombustible === 'todos'
          ? true
          : filtroCombustible === 'gasolina'
          ? comb === 'gasolina'
          : comb.includes('diesel') || comb.includes('diésel');

      return matchEstado && matchComb && matchTexto;
    });
  }, [items, tab, busquedaVehiculo, filtroCombustible, filtroEstado]);

  const abrirNuevo = () => {
    setEditando(null);
    setNombre('');
    setCorreo('');
    setPassword('');
    setPasswordConfirm('');
    setTelefono('');
    setCargo('');
    setPlaca('');
    setMarca('');
    setModelo('');
    setAnio('');
    setRendimiento('');
    setFotoVehiculo(null);
    setFotoVehiculoActual(null);
    setQuitarFotoVehiculo(false);
    setCombustible('Diesel');
    setNombreGas('');
    setDireccionGas('');
    setCodigoQr('');
    setRequiereQr(true);
    setModalVisible(true);
  };

  const abrirEditar = (item: any) => {
    setEditando(item);
    if (tab === 'conductores') {
      setNombre(item.usuario?.name || '');
      setCorreo(item.usuario?.email || '');
      setPassword('');
      setPasswordConfirm('');
      setTelefono(item.telefono || '');
      setCargo(item.cargo === 'jefe_cuadrilla' ? 'tecnico_jefe_cuadrilla' : (item.cargo || ''));
    } else if (tab === 'vehiculos') {
      setPlaca(item.placa || '');
      setMarca(item.marca || '');
      setModelo(item.modelo || '');
      setAnio(item.anio ? String(item.anio) : '');
      setRendimiento(item.rendimiento_km_litro == null ? '' : String(item.rendimiento_km_litro));
      setFotoVehiculo(null);
      setFotoVehiculoActual(item.foto_url || null);
      setQuitarFotoVehiculo(false);
      const comb = (item.tipo_combustible || '').toLowerCase();
      setCombustible(comb === 'gasolina' ? 'Gasolina' : 'Diesel');
    } else {
      setNombreGas(item.nombre || '');
      setDireccionGas(item.direccion || '');
      setCodigoQr(item.codigo_qr || '');
      setRequiereQr(item.requiere_qr !== false);
    }
    setModalVisible(true);
  };

  const confirmarDesactivar = (item: any) => {
    Alert.alert(
      'Desactivar',
      '¿Desactivar este registro? Dejará de estar disponible, pero no se borra y se puede reactivar después.',
      [
        { text: 'Cancelar', style: 'cancel' },
        {
          text: 'Desactivar',
          style: 'destructive',
          onPress: async () => {
            try {
              const res = await fetchAutenticado(`${API_URL}/${tab}/${item.id}`, {
                method: 'DELETE',
                headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
              });
              if (!res.ok) throw new Error('No se pudo desactivar el registro.');
              Alert.alert('Éxito', 'Registro exitoso');
              cargarDatos();
            } catch (e: any) {
              Alert.alert('Error', e.message);
            }
          },
        },
      ]
    );
  };

  const confirmarReactivar = (item: any) => {
    Alert.alert(
      'Reactivar',
      '¿Reactivar este registro? Volverá a estar disponible en el sistema.',
      [
        { text: 'Cancelar', style: 'cancel' },
        {
          text: 'Reactivar',
          onPress: async () => {
            try {
              const res = await fetchAutenticado(`${API_URL}/${tab}/${item.id}`, {
                method: 'PUT',
                headers: {
                  Accept: 'application/json',
                  'Content-Type': 'application/json',
                  Authorization: `Bearer ${token}`,
                },
                body: JSON.stringify({ activo: true }),
              });
              if (!res.ok) throw new Error('No se pudo reactivar el registro.');
              Alert.alert('Éxito', 'Registro reactivado');
              cargarDatos();
            } catch (e: any) {
              Alert.alert('Error', e.message);
            }
          },
        },
      ]
    );
  };

  const mostrarOpciones = (item: any) => {
    if (!esAdmin) return;
    const titulo =
      tab === 'conductores'
        ? item.usuario?.name || `Conductor #${item.id}`
        : tab === 'vehiculos'
        ? `${item.placa} · ${item.marca} ${item.modelo}`
        : item.nombre;

    const botones: any[] = [];
    if (tab === 'gasolineras') {
      botones.push({ text: 'Ver código QR', onPress: () => setQrModal(item) });
    }
    botones.push({ text: 'Editar', onPress: () => abrirEditar(item) });
    if (item.activo) {
      botones.push({
        text: 'Desactivar',
        style: 'destructive',
        onPress: () => confirmarDesactivar(item),
      });
    } else {
      botones.push({ text: 'Reactivar', onPress: () => confirmarReactivar(item) });
    }
    botones.push({ text: 'Cancelar', style: 'cancel' });

    Alert.alert(titulo, undefined, botones);
  };

  const guardar = async () => {
    const nombreNormalizado = nombre.trim().replace(/\s+/g, ' ');
    const correoNormalizado = correo.trim();
    if (tab === 'conductores') {
      if (nombreNormalizado.length < 2 || nombreNormalizado.length > 100 || !/^\p{L}[\p{L} .'-]*$/u.test(nombreNormalizado) || nombreNormalizado.replace(/[^\p{L}]/gu, '').length < 2 || /[.'-]{2,}/.test(nombreNormalizado)) return Alert.alert('Revisa los datos', 'Ingresa un nombre válido (2 a 100 caracteres, sin signos repetidos).');
      if (correoNormalizado.length > 254 || !/^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$/.test(correoNormalizado) || correoNormalizado.includes('..')) return Alert.alert('Revisa los datos', 'Escribe un correo válido, por ejemplo nombre@empresa.com.');
      const phoneDigits = telefono.replace(/[^0-9]/g, '');
      if (!/^[0-9 \-+()]+$/.test(telefono.trim()) || !(phoneDigits.length === 8 || (phoneDigits.startsWith('504') && phoneDigits.length === 11))) return Alert.alert('Revisa los datos', 'Escribe un teléfono de 8 dígitos, por ejemplo 9999-9999.');
      if (!['tecnico', 'técnico', 'jefe de cuadrilla', 'tecnico_jefe_cuadrilla', 'jefe_cuadrilla'].includes(cargo.trim().toLowerCase())) return Alert.alert('Revisa los datos', 'Selecciona un cargo de la lista.');
      if (!editando && items.some((item) => item.usuario?.email?.trim().toLowerCase() === correoNormalizado.toLowerCase())) return Alert.alert('Revisa los datos', 'Ya existe un usuario con ese correo.');
      if (!editando || password) {
        const common = ['12345678','123456789','1234567890','password','password1','contraseña','contrasena1','qwertyui','qwerty123','abcd1234','11111111','00000000','admin123','gestcom1'];
        if (password.startsWith(' ') || password.endsWith(' ') || password.length < 8 || password.length > 128) return Alert.alert('Revisa los datos', 'La contraseña debe tener entre 8 y 128 caracteres y no empezar ni terminar con espacios.');
        if (!/[a-záéíóúñ]/i.test(password) || !/\d/.test(password)) return Alert.alert('Revisa los datos', 'Usa letras y números en la contraseña.');
        if (common.includes(password.toLowerCase())) return Alert.alert('Revisa los datos', 'Esa contraseña es muy común. Elige otra.');
        if (password.toLowerCase() === correoNormalizado.toLowerCase() || password.toLowerCase() === correoNormalizado.split('@')[0].toLowerCase() || password.toLowerCase() === nombreNormalizado.replace(/\s+/g, '').toLowerCase()) return Alert.alert('Revisa los datos', 'La contraseña no puede ser tu correo ni tu nombre.');
        if (password !== passwordConfirm) return Alert.alert('Revisa los datos', 'Las contraseñas no coinciden.');
      }
    } else if (tab === 'vehiculos') {
      const placaNorm = placa.trim().toUpperCase();
      if (placaNorm.length < 4 || placaNorm.length > 15 || !/^[A-Z0-9 -]+$/.test(placaNorm)) return Alert.alert('Revisa los datos', 'La placa debe tener entre 4 y 15 caracteres y solo letras, números, espacios y guiones.');
      if (!marca.trim() || marca.trim().length > 50 || !/^[a-zA-Z0-9\p{L}][a-zA-Z0-9\p{L} .\-/+]*$/u.test(marca.trim())) return Alert.alert('Revisa los datos', 'Ingresa una marca válida (máximo 50 caracteres).');
      if (!modelo.trim() || modelo.trim().length > 80 || !/^[a-zA-Z0-9\p{L}][a-zA-Z0-9\p{L} .\-/+]*$/u.test(modelo.trim())) return Alert.alert('Revisa los datos', 'Ingresa un modelo válido (máximo 80 caracteres).');
      const year = Number(anio.trim());
      if (anio.trim() && (!/^\d{4}$/.test(anio.trim()) || year < 1980 || year > new Date().getFullYear() + 1)) return Alert.alert('Revisa los datos', `El año debe tener 4 dígitos y estar entre 1980 y ${new Date().getFullYear() + 1}.`);
      const consumo = rendimiento.trim().replace(',', '.');
      if (consumo && (!/^\d{1,2}(\.\d{1,2})?$/.test(consumo) || Number(consumo) < 0.1 || Number(consumo) > 99.9)) return Alert.alert('Revisa los datos', 'El rendimiento debe estar entre 0.1 y 99.9 km por litro (máximo 2 decimales).');
    } else {
      const nombreLimpio = nombreGas.trim().replace(/\s+/g, ' ');
      if (nombreLimpio.length < 2 || nombreLimpio.length > 100 || !/^[\p{L}0-9 .,\-&'#()]+$/u.test(nombreLimpio)) return Alert.alert('Revisa los datos', 'Ingresa un nombre de gasolinera válido.');
      if (direccionGas.trim().length > 255 || (direccionGas.trim() && !/^[\p{L}0-9 .,\-#/()]+$/u.test(direccionGas.trim()))) return Alert.alert('Revisa los datos', 'La dirección contiene caracteres no permitidos o supera 255 caracteres.');
      if (requiereQr && (codigoQr.trim().length < 3 || codigoQr.trim().length > 100 || !/^[a-zA-Z0-9_\-:.]+$/.test(codigoQr.trim()))) return Alert.alert('Revisa los datos', 'El código QR debe tener entre 3 y 100 caracteres y solo letras, números y _ - : .');
    }
    let body: any = {};
    if (tab === 'conductores') {
      body = {
        nombre: nombre.trim(),
        correo: correo.trim(),
        telefono: telefono.replace(/\D/g, '').replace(/^504(?=\d{8}$)/, ''),
        cargo: cargo.trim().toLowerCase() === 'jefe_cuadrilla' ? 'tecnico_jefe_cuadrilla' : cargo.trim().toLowerCase(),
      };
      if (password.trim()) {
        body.contrasena = password;
      }
    } else if (tab === 'vehiculos') {
      body = {
        placa: placa.trim(),
        marca: marca.trim(),
        modelo: modelo.trim(),
        anio: anio.trim() ? parseInt(anio.trim(), 10) : null,
        rendimiento_km_litro: rendimiento.trim() ? Number(rendimiento.trim().replace(',', '.')) : null,
        tipo_combustible: combustible === 'Gasolina' ? 'gasolina' : 'diesel',
      };
    } else {
      body = {
        nombre: nombreGas.trim(),
        direccion: direccionGas.trim(),
        codigo_qr: requiereQr ? codigoQr.trim() : null,
        requiere_qr: requiereQr,
      };
    }

    setSaving(true);
    try {
      const url = editando ? `${API_URL}/${tab}/${editando.id}` : `${API_URL}/${tab}`;
      const method = editando ? 'PUT' : 'POST';
      const res = await fetchAutenticado(url, {
        method,
        headers: {
          Accept: 'application/json',
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify(body),
      });
      const json = await res.json();
      if (!res.ok) throw new Error(json.mensaje || json.message || 'No se pudo guardar.');

      let avisoFoto: string | null = null;
      if (tab === 'vehiculos') {
        const vehiculoId = editando?.id || json.id;
        if (vehiculoId && fotoVehiculo) {
          try {
            const form = new FormData();
            form.append('foto', { uri: fotoVehiculo.uri, name: fotoVehiculo.fileName || 'vehiculo.jpg', type: fotoVehiculo.mimeType || 'image/jpeg' } as any);
            const upload = await fetchAutenticado(`${API_URL}/vehiculos/${vehiculoId}/foto`, { method: 'POST', headers: { Accept: 'application/json', Authorization: `Bearer ${token}` }, body: form });
            if (!upload.ok) avisoFoto = 'El vehículo se guardó, pero no se pudo subir la fotografía. Intenta editarlo para volver a subirla.';
          } catch { avisoFoto = 'El vehículo se guardó, pero no se pudo subir la fotografía. Intenta editarlo para volver a subirla.'; }
        } else if (vehiculoId && editando && quitarFotoVehiculo) {
          try {
            const remove = await fetchAutenticado(`${API_URL}/vehiculos/${vehiculoId}/foto`, { method: 'DELETE', headers: { Accept: 'application/json', Authorization: `Bearer ${token}` } });
            if (!remove.ok) avisoFoto = 'El vehículo se guardó, pero no se pudo eliminar la fotografía.';
          } catch { avisoFoto = 'El vehículo se guardó, pero no se pudo eliminar la fotografía.'; }
        }
      }

      setModalVisible(false);
      Alert.alert(avisoFoto ? 'Registro guardado' : 'Éxito', avisoFoto || 'Registro exitoso');
      cargarDatos();
    } catch (e: any) {
      Alert.alert('Error', e.message);
    } finally {
      setSaving(false);
    }
  };

  const handleChangeNombreGas = (texto: string) => {
    setNombreGas(texto);
    if (!editando) {
      const limpio = texto
        .trim()
        .toUpperCase()
        .replace(/[^A-Z0-9]+/g, '_')
        .replace(/^_+|_+$/g, '');
      setCodigoQr(`QR-${limpio}`);
    }
  };

  return (
    <View style={styles.flex}>
      {/* Toolbar morado idéntico a fragment_catalogos.xml */}
      <View style={styles.topHeader}>
        <View style={{ flexDirection: 'row', alignItems: 'center' }}>
          {onBack && (
            <TouchableOpacity onPress={onBack} style={styles.backBtn}>
              <Text style={{ fontSize: 22, color: colors.blanco }}>←</Text>
            </TouchableOpacity>
          )}
          <Text style={styles.topHeaderTitle}>Catálogos</Text>
        </View>
        {esAdmin && (
          <TouchableOpacity style={styles.btnNuevo} onPress={abrirNuevo}>
            <Text style={styles.btnNuevoText}>＋ Nuevo</Text>
          </TouchableOpacity>
        )}
      </View>

      {/* Selector de pestañas */}
      <View style={styles.tabsRow}>
        {(
          [
            { id: 'conductores', label: 'Conductores' },
            { id: 'vehiculos', label: 'Vehículos' },
            { id: 'gasolineras', label: 'Gasolineras' },
          ] as const
        ).map((t) => (
          <TouchableOpacity
            key={t.id}
            style={[styles.tabBtn, tab === t.id && styles.tabBtnActive]}
            onPress={() => setTab(t.id)}
          >
            <Text style={[styles.tabText, tab === t.id && styles.tabTextActive]}>{t.label}</Text>
          </TouchableOpacity>
        ))}
      </View>

      {/* Búsqueda común y filtros del catálogo */}
      {
        <View style={styles.filtrosVehiculosBox}>
          <TextInput
            style={styles.searchInput}
            placeholder={tab === 'conductores' ? 'Buscar por nombre, correo o teléfono...' : tab === 'vehiculos' ? 'Buscar por placa, marca, modelo...' : 'Buscar gasolinera o dirección...'}
            placeholderTextColor={colors.textoSecundario}
            value={busquedaVehiculo}
            onChangeText={setBusquedaVehiculo}
          />
          <View style={styles.combFilterRow}>
            {([{ id: 'todos', label: 'Todos' }, { id: 'activos', label: 'Activos' }, { id: 'inactivos', label: 'Inactivos' }] as const).map((f) => <TouchableOpacity key={f.id} style={[styles.filterChip, filtroEstado === f.id && styles.filterChipActive]} onPress={() => setFiltroEstado(f.id)}><Text style={[styles.filterChipText, filtroEstado === f.id && styles.filterChipTextActive]}>{f.label}</Text></TouchableOpacity>)}
          </View>
          {tab === 'vehiculos' && <View style={styles.combFilterRow}>
            {(
              [
                { id: 'todos', label: 'Todos' },
                { id: 'gasolina', label: 'Gasolina' },
                { id: 'diesel', label: 'Diesel' },
              ] as const
            ).map((f) => (
              <TouchableOpacity
                key={f.id}
                style={[styles.filterChip, filtroCombustible === f.id && styles.filterChipActive]}
                onPress={() => setFiltroCombustible(f.id)}
              >
                <Text
                  style={[
                    styles.filterChipText,
                    filtroCombustible === f.id && styles.filterChipTextActive,
                  ]}
                >
                  {f.label}
                </Text>
              </TouchableOpacity>
            ))}
          </View>
          }
        </View>
      }

      <FlatList
        data={itemsFiltrados}
        keyExtractor={(item) => String(item.id)}
        contentContainerStyle={styles.list}
        renderItem={({ item }) => {
          const inactivoTag = !item.activo ? ' · inactivo' : '';
          let titulo = '';
          let subtitulo = '';

          if (tab === 'conductores') {
            titulo = item.usuario?.name || `Conductor #${item.id}`;
            subtitulo = `${item.telefono} · ${item.cargo}${inactivoTag}`;
          } else if (tab === 'vehiculos') {
            titulo = `${item.placa} · ${item.marca} ${item.modelo}`;
            subtitulo = `${item.tipo_combustible}${inactivoTag}`;
          } else {
            titulo = item.nombre;
            subtitulo = `${item.direccion || '—'} · QR: ${item.codigo_qr}${inactivoTag}`;
          }

          return (
            <TouchableOpacity
              style={styles.card}
              activeOpacity={0.8}
              onPress={() => mostrarOpciones(item)}
            >
              <View style={{ flex: 1 }}>
                <Text style={styles.cardTitle}>{titulo}</Text>
                <Text style={styles.cardSub}>{subtitulo}</Text>
              </View>
              {esAdmin && <Text style={{ color: colors.textoSecundario, fontSize: 18 }}>⋮</Text>}
            </TouchableOpacity>
          );
        }}
        ListEmptyComponent={
          loading ? (
            <ActivityIndicator color={colors.marca} style={{ marginTop: 30 }} />
          ) : (
            <Text style={styles.emptyText}>No hay registros en este catálogo.</Text>
          )
        }
      />

      {/* MODAL INFERIOR CON KEYBOARD AVOIDING VIEW PARA IOS */}
      <Modal
        visible={modalVisible}
        transparent
        animationType="slide"
        onRequestClose={() => setModalVisible(false)}
      >
        <KeyboardAvoidingView
          style={styles.modalOverlay}
          behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
        >
          <TouchableOpacity
            style={StyleSheet.absoluteFill}
            activeOpacity={1}
            onPress={() => setModalVisible(false)}
          />

          <View style={styles.bottomSheet}>
            <View style={styles.sheetHandle} />
            <ScrollView
              bounces={false}
              keyboardShouldPersistTaps="handled"
              showsVerticalScrollIndicator={false}
              contentContainerStyle={styles.sheetScroll}
            >
              <Text style={styles.modalTitle}>
                {editando
                  ? tab === 'conductores'
                    ? 'Editar conductor'
                    : tab === 'vehiculos'
                    ? 'Editar vehículo'
                    : 'Editar gasolinera'
                  : tab === 'conductores'
                  ? 'Nuevo conductor'
                  : tab === 'vehiculos'
                  ? 'Nuevo vehículo'
                  : 'Nueva gasolinera'}
              </Text>

              {tab === 'conductores' && (
                <>
                  <Text style={styles.inputLabel}>Nombre</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Nombre"
                    placeholderTextColor={colors.textoSecundario}
                    value={nombre}
                    onChangeText={setNombre}
                  />

                  <Text style={styles.inputLabel}>Correo electrónico</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Correo electrónico"
                    placeholderTextColor={colors.textoSecundario}
                    keyboardType="email-address"
                    autoCapitalize="none"
                    value={correo}
                    onChangeText={setCorreo}
                  />

                  <Text style={styles.inputLabel}>
                    {editando ? 'Contraseña (opcional)' : 'Contraseña'}
                  </Text>
                  <TextInput
                    style={styles.input}
                    placeholder={editando ? 'Contraseña (opcional)' : 'Contraseña'}
                    placeholderTextColor={colors.textoSecundario}
                    secureTextEntry
                    value={password}
                    onChangeText={setPassword}
                    maxLength={128}
                  />
                  {(!editando || !!password) && <><Text style={styles.inputLabel}>Confirmar contraseña</Text><TextInput style={styles.input} placeholder="Repite la contraseña" placeholderTextColor={colors.textoSecundario} secureTextEntry value={passwordConfirm} onChangeText={setPasswordConfirm} maxLength={128} /></>}

                  <Text style={styles.inputLabel}>Teléfono</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Teléfono"
                    placeholderTextColor={colors.textoSecundario}
                    keyboardType="phone-pad"
                    value={telefono}
                    onChangeText={setTelefono}
                  />

                  <Text style={styles.inputLabel}>Cargo</Text>
                  <View style={styles.combRow}>{[{ value: 'tecnico', label: 'Técnico' }, { value: 'tecnico_jefe_cuadrilla', label: 'Jefe de cuadrilla' }].map((option) => <TouchableOpacity key={option.value} style={[styles.combChip, cargo === option.value && styles.combChipActive]} onPress={() => setCargo(option.value)}><Text style={[styles.combChipText, cargo === option.value && styles.combChipTextActive]}>{option.label}</Text></TouchableOpacity>)}</View>
                </>
              )}

              {tab === 'vehiculos' && (
                <>
                  <Text style={styles.inputLabel}>Placa</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Placa"
                    placeholderTextColor={colors.textoSecundario}
                    autoCapitalize="characters"
                    value={placa}
                    onChangeText={setPlaca}
                  />

                  <Text style={styles.inputLabel}>Marca</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Marca"
                    placeholderTextColor={colors.textoSecundario}
                    value={marca}
                    onChangeText={setMarca}
                  />

                  <Text style={styles.inputLabel}>Modelo</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Modelo"
                    placeholderTextColor={colors.textoSecundario}
                    value={modelo}
                    onChangeText={setModelo}
                  />

                  <Text style={styles.inputLabel}>Año</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Año"
                    placeholderTextColor={colors.textoSecundario}
                    keyboardType="number-pad"
                    value={anio}
                    onChangeText={setAnio}
                  />

                  <Text style={styles.inputLabel}>Rendimiento (km/L, opcional)</Text>
                  <TextInput style={styles.input} placeholder="8.0" placeholderTextColor={colors.textoSecundario} keyboardType="decimal-pad" value={rendimiento} onChangeText={setRendimiento} />

                  {(fotoVehiculo || fotoVehiculoActual) && !quitarFotoVehiculo && <Image source={{ uri: fotoVehiculo?.uri || normalizarUrlApi(fotoVehiculoActual || '') }} style={styles.vehiclePhoto} />}
                  <View style={styles.photoActions}><TouchableOpacity style={styles.photoButton} onPress={async () => { const result = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ImagePicker.MediaTypeOptions.Images, allowsEditing: true, aspect: [4, 3], quality: 0.8 }); if (!result.canceled && result.assets[0]) { setFotoVehiculo(result.assets[0]); setQuitarFotoVehiculo(false); } }}><Text style={styles.photoButtonText}>{fotoVehiculo || fotoVehiculoActual ? 'Cambiar fotografía' : 'Elegir fotografía'}</Text></TouchableOpacity>{(fotoVehiculo || fotoVehiculoActual) && !quitarFotoVehiculo && <TouchableOpacity onPress={() => { setFotoVehiculo(null); setQuitarFotoVehiculo(!!fotoVehiculoActual); setFotoVehiculoActual(null); }}><Text style={styles.removePhotoText}>Quitar</Text></TouchableOpacity>}</View>

                  <Text style={styles.inputLabel}>Tipo de combustible</Text>
                  <View style={styles.combRow}>
                    {(['Diesel', 'Gasolina'] as const).map((tipo) => (
                      <TouchableOpacity
                        key={tipo}
                        style={[styles.combChip, combustible === tipo && styles.combChipActive]}
                        onPress={() => setCombustible(tipo)}
                      >
                        <Text
                          style={[
                            styles.combChipText,
                            combustible === tipo && styles.combChipTextActive,
                          ]}
                        >
                          {tipo}
                        </Text>
                      </TouchableOpacity>
                    ))}
                  </View>
                </>
              )}

              {tab === 'gasolineras' && (
                <>
                  <Text style={styles.inputLabel}>Nombre</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Nombre"
                    placeholderTextColor={colors.textoSecundario}
                    value={nombreGas}
                    onChangeText={handleChangeNombreGas}
                  />

                  <Text style={styles.inputLabel}>Dirección</Text>
                  <TextInput
                    style={styles.input}
                    placeholder="Dirección"
                    placeholderTextColor={colors.textoSecundario}
                    value={direccionGas}
                    onChangeText={setDireccionGas}
                  />

                  <View style={styles.qrToggleRow}><Text style={styles.inputLabel}>Requiere escanear QR</Text><Switch value={requiereQr} onValueChange={setRequiereQr} trackColor={{ true: colors.marca }} /></View>
                  {requiereQr && <><Text style={styles.inputLabel}>Código QR</Text><TextInput
                    style={styles.input}
                    placeholder="Código QR"
                    placeholderTextColor={colors.textoSecundario}
                    value={codigoQr}
                    onChangeText={setCodigoQr}
                  /></>}
                </>
              )}

              <View style={styles.modalActions}>
                <TouchableOpacity
                  style={styles.btnCancel}
                  onPress={() => setModalVisible(false)}
                >
                  <Text style={styles.btnCancelText}>Cancelar</Text>
                </TouchableOpacity>

                <TouchableOpacity
                  style={[styles.btnSave, saving && { opacity: 0.7 }]}
                  onPress={guardar}
                  disabled={saving}
                >
                  {saving ? (
                    <ActivityIndicator color={colors.blanco} />
                  ) : (
                    <Text style={styles.btnSaveText}>Guardar</Text>
                  )}
                </TouchableOpacity>
              </View>
            </ScrollView>
          </View>
        </KeyboardAvoidingView>
      </Modal>

      {/* Modal visor de Código QR */}
      <Modal visible={!!qrModal} transparent animationType="fade">
        <View style={styles.centerOverlay}>
          <View style={styles.qrCard}>
            <Text style={styles.modalTitle}>{qrModal?.nombre}</Text>
            {qrModal?.codigo_qr && (
              <Image
                source={{
                  uri: `https://api.qrserver.com/v1/create-qr-code/?size=240x240&data=${encodeURIComponent(
                    qrModal.codigo_qr
                  )}`,
                }}
                style={{ width: 220, height: 220, marginVertical: 8 }}
              />
            )}
            <Text style={styles.qrCodeBig}>{qrModal?.codigo_qr}</Text>
            <TouchableOpacity style={styles.btnQrClose} onPress={() => setQrModal(null)}>
              <Text style={styles.btnSaveText}>Aceptar</Text>
            </TouchableOpacity>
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
    justifyContent: 'space-between',
    backgroundColor: colors.marca,
    paddingHorizontal: 16,
    paddingVertical: 14,
  },
  backBtn: { marginRight: 8, padding: 4 },
  topHeaderTitle: { fontSize: 18, fontWeight: '700', color: colors.blanco },
  btnNuevo: {
    backgroundColor: colors.marcaClaro,
    paddingHorizontal: 14,
    height: 36,
    borderRadius: 18,
    justifyContent: 'center',
  },
  btnNuevoText: { color: colors.marcaOscuro, fontWeight: '700', fontSize: 12 },
  tabsRow: {
    flexDirection: 'row',
    backgroundColor: colors.blanco,
    padding: 12,
    gap: 8,
  },
  tabBtn: {
    flex: 1,
    height: 40,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colors.borde,
    justifyContent: 'center',
    alignItems: 'center',
  },
  tabBtnActive: { backgroundColor: colors.marcaClaro, borderColor: colors.marca },
  tabText: { fontSize: 13, fontWeight: '600', color: colors.textoSecundario },
  tabTextActive: { color: colors.marcaOscuro, fontWeight: '700' },
  filtrosVehiculosBox: {
    backgroundColor: colors.blanco,
    paddingHorizontal: 12,
    paddingBottom: 12,
  },
  searchInput: {
    backgroundColor: colors.fondo,
    borderWidth: 1,
    borderColor: colors.borde,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 14,
    color: colors.textoPrincipal,
  },
  combFilterRow: { flexDirection: 'row', gap: 8, marginTop: 8 },
  filterChip: {
    flex: 1,
    height: 36,
    borderRadius: 8,
    borderWidth: 1,
    borderColor: colors.borde,
    justifyContent: 'center',
    alignItems: 'center',
  },
  filterChipActive: { backgroundColor: colors.marcaClaro, borderColor: colors.marca },
  filterChipText: { fontSize: 12, color: colors.textoSecundario, fontWeight: '600' },
  filterChipTextActive: { color: colors.marcaOscuro, fontWeight: '700' },
  list: { paddingHorizontal: 20, paddingTop: 16, paddingBottom: 88 },
  card: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 16,
    borderWidth: 1,
    borderColor: colors.borde,
    marginBottom: 10,
  },
  cardTitle: { fontSize: 16, fontWeight: '700', color: colors.textoPrincipal },
  cardSub: { fontSize: 13, color: colors.textoSecundario, marginTop: 2 },
  emptyText: { textAlign: 'center', color: colors.textoSecundario, marginTop: 40 },
  modalOverlay: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.5)',
    justifyContent: 'flex-end',
  },
  bottomSheet: {
    backgroundColor: colors.blanco,
    borderTopLeftRadius: 24,
    borderTopRightRadius: 24,
    maxHeight: '85%',
    paddingHorizontal: 20,
    paddingTop: 12,
  },
  sheetHandle: {
    width: 40,
    height: 4,
    borderRadius: 2,
    backgroundColor: colors.borde,
    alignSelf: 'center',
    marginBottom: 12,
  },
  sheetScroll: { paddingBottom: 32 },
  modalTitle: { fontSize: 18, fontWeight: '700', color: colors.textoPrincipal, marginBottom: 8 },
  inputLabel: { fontSize: 12, fontWeight: '700', color: colors.textoPrincipal, marginTop: 10, marginBottom: 4 },
  input: {
    backgroundColor: colors.fondo,
    borderWidth: 1,
    borderColor: colors.borde,
    borderRadius: 12,
    padding: 12,
    fontSize: 15,
    color: colors.textoPrincipal,
  },
  qrToggleRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 12 },
  vehiclePhoto: { width: '100%', height: 150, borderRadius: 12, marginTop: 12, backgroundColor: colors.fondo },
  photoActions: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 8 },
  photoButton: { paddingVertical: 10, paddingHorizontal: 12, borderRadius: 10, backgroundColor: colors.marcaClaro },
  photoButtonText: { color: colors.marcaOscuro, fontWeight: '700' },
  removePhotoText: { color: colors.vencida, fontWeight: '700', padding: 10 },
  combRow: { flexDirection: 'row', gap: 8, marginTop: 4 },
  combChip: {
    flex: 1,
    height: 42,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colors.borde,
    justifyContent: 'center',
    alignItems: 'center',
    backgroundColor: colors.fondo,
  },
  combChipActive: { backgroundColor: colors.marcaClaro, borderColor: colors.marca },
  combChipText: { fontSize: 14, fontWeight: '600', color: colors.textoSecundario },
  combChipTextActive: { color: colors.marcaOscuro, fontWeight: '700' },
  modalActions: { flexDirection: 'row', gap: 10, marginTop: 20 },
  btnCancel: {
    flex: 1,
    height: 48,
    borderRadius: 24,
    borderWidth: 1,
    borderColor: colors.borde,
    justifyContent: 'center',
    alignItems: 'center',
  },
  btnCancelText: { color: colors.textoSecundario, fontWeight: '700' },
  btnSave: {
    flex: 1,
    height: 48,
    borderRadius: 24,
    backgroundColor: colors.marca,
    justifyContent: 'center',
    alignItems: 'center',
  },
  btnSaveText: { color: colors.blanco, fontWeight: '700' },
  centerOverlay: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.55)',
    justifyContent: 'center',
    alignItems: 'center',
    padding: 24,
  },
  qrCard: {
    backgroundColor: colors.blanco,
    borderRadius: 20,
    padding: 24,
    width: '100%',
    alignItems: 'center',
    gap: 10,
  },
  qrCodeBig: {
    fontSize: 16,
    fontWeight: '700',
    color: colors.textoPrincipal,
  },
  btnQrClose: {
    marginTop: 10,
    backgroundColor: colors.marca,
    paddingHorizontal: 32,
    height: 44,
    borderRadius: 22,
    justifyContent: 'center',
    alignItems: 'center',
  },
});
