import React, { useState } from 'react';
import { fetchAutenticado } from '../api/apiClient';
import { View, Text, StyleSheet, TouchableOpacity, Modal, TextInput, KeyboardAvoidingView, ScrollView, Platform, ActivityIndicator, Alert } from 'react-native';
import { API_URL } from '../api/config';
import { colors } from '../theme/colors';

interface Props {
  user: any;
  token: string;
  onLogout: () => void;
  onBack?: () => void;
  showBack?: boolean;
}

export default function PerfilScreen({ user, token, onLogout, onBack, showBack = true }: Props) {
  const [passwordVisible, setPasswordVisible] = useState(false);
  const [passwordSaving, setPasswordSaving] = useState(false);
  const [actual, setActual] = useState('');
  const [nueva, setNueva] = useState('');
  const [confirmar, setConfirmar] = useState('');
  const [passwordError, setPasswordError] = useState('');
  const [logoutVisible, setLogoutVisible] = useState(false);
  const esConductor = user?.rol === 'conductor';
  const etiquetaRol = esConductor
    ? 'CONDUCTOR'
    : user?.rol === 'admin'
    ? 'Administrador'
    : 'Supervisor';

  return (
    <View style={styles.flex}>
      <View style={styles.topHeader}>
        {showBack && onBack && (
          <TouchableOpacity onPress={onBack} style={styles.backBtn}>
            <Text style={{ fontSize: 22, color: colors.blanco }}>←</Text>
          </TouchableOpacity>
        )}
        <Text style={styles.topHeaderTitle}>Datos de mi cuenta</Text>
      </View>

      <ScrollView style={styles.body} contentContainerStyle={styles.bodyContent} keyboardShouldPersistTaps="handled">
        <View style={styles.card}>
          <View style={styles.avatar}><Text style={styles.avatarText}>{(user?.nombre || '?').trim().split(/\s+/).slice(0, 2).map((p: string) => p[0]?.toUpperCase()).join('')}</Text></View>
          <View style={styles.rolBadge}>
            <Text style={styles.rolText}>{etiquetaRol}</Text>
          </View>
          <Text style={styles.nombre}>{user?.nombre || ''}</Text>
          <Text style={styles.correo}>{user?.correo || ''}</Text>
        </View>

        <View style={styles.infoCard}>
          <Text style={styles.infoTitle}>Información de la cuenta</Text>
          <Text style={styles.detailLabel}>Nombre</Text><Text style={styles.detailValue}>{user?.nombre || '—'}</Text>
          <Text style={styles.detailLabel}>Correo electrónico</Text><Text style={styles.detailValue}>{user?.correo || '—'}</Text>
          {!!user?.telefono && <><Text style={styles.detailLabel}>Teléfono</Text><Text style={styles.detailValue}>{user.telefono}</Text></>}
          {!!user?.cargo && <><Text style={styles.detailLabel}>Cargo</Text><Text style={styles.detailValue}>{user.cargo}</Text></>}
          {esConductor && !!user?.licencia && <><Text style={styles.detailLabel}>Licencia</Text><Text style={styles.detailValue}>{user.licencia}</Text></>}
          {esConductor && !!user?.vehiculo && <><Text style={styles.detailLabel}>Vehículo asignado</Text><Text style={styles.detailValue}>{typeof user.vehiculo === 'string' ? user.vehiculo : `${user.vehiculo.placa || ''} ${user.vehiculo.marca || ''} ${user.vehiculo.modelo || ''}`.trim()}</Text></>}
        </View>

        <TouchableOpacity style={styles.btnPassword} onPress={() => { setActual(''); setNueva(''); setConfirmar(''); setPasswordError(''); setPasswordVisible(true); }}>
          <Text style={styles.btnPasswordText}>Cambiar contraseña</Text>
        </TouchableOpacity>

        {esConductor && (
          <View style={styles.infoCard}>
            <Text style={styles.infoTitle}>Tu información es personal</Text>
            <Text style={styles.infoSub}>
              Solo puedes consultar y gestionar tus propias solicitudes.
            </Text>
            <Text style={[styles.infoSub, { marginTop: 8 }]}>
              Si necesitas actualizar tus datos, contacta al administrador.
            </Text>
          </View>
        )}

        <View style={{ flex: 1 }} />

        {esConductor && (
          <Text style={styles.logoutNote}>
            Al salir, volverás a la pantalla de acceso. Tus solicitudes y evidencias guardadas se
            conservarán.
          </Text>
        )}

        <TouchableOpacity style={styles.btnLogout} onPress={() => setLogoutVisible(true)}>
          <Text style={styles.btnLogoutText}>Cerrar sesión</Text>
        </TouchableOpacity>
      </ScrollView>

      <Modal visible={passwordVisible} transparent animationType="slide" onRequestClose={() => setPasswordVisible(false)}>
        <KeyboardAvoidingView style={styles.modalBackdrop} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
          <ScrollView contentContainerStyle={styles.modalScroll} keyboardShouldPersistTaps="handled"><View style={styles.modalCard}>
            <Text style={styles.modalTitle}>Cambiar contraseña</Text>
            {([[actual, setActual, 'Contraseña actual'], [nueva, setNueva, 'Nueva contraseña'], [confirmar, setConfirmar, 'Repite la nueva contraseña']] as const).map(([value, setter, label]) => <TextInput key={label} style={styles.passwordInput} placeholder={label} value={value} onChangeText={(v) => { setter(v); setPasswordError(''); }} secureTextEntry maxLength={128} autoCapitalize="none" />)}
            {!!passwordError && <Text style={styles.errorText}>{passwordError}</Text>}
            <View style={styles.modalActions}><TouchableOpacity style={styles.cancelButton} onPress={() => setPasswordVisible(false)}><Text style={styles.cancelText}>Cancelar</Text></TouchableOpacity><TouchableOpacity style={styles.confirmButton} disabled={passwordSaving} onPress={async () => {
              if (!actual.trim()) return setPasswordError('Ingresa tu contraseña actual.');
              if (nueva.startsWith(' ') || nueva.endsWith(' ')) return setPasswordError('La contraseña no puede empezar ni terminar con espacios.');
              if (nueva.length < 8 || nueva.length > 128) return setPasswordError('La contraseña debe tener entre 8 y 128 caracteres.');
              if (!/[a-záéíóúñ]/i.test(nueva) || !/\d/.test(nueva)) return setPasswordError('Usa letras y números en la contraseña.');
              if (['12345678', '123456789', '1234567890', 'password', 'password1', 'contraseña', 'contrasena1', 'qwertyui', 'qwerty123', 'abcd1234', '11111111', '00000000', 'admin123', 'gestcom1'].includes(nueva.toLowerCase())) return setPasswordError('Esa contraseña es muy común. Elige otra.');
              const correoNormalizado = String(user?.correo || '').trim().toLowerCase();
              if (nueva.toLowerCase() === correoNormalizado || (correoNormalizado.split('@')[0] && nueva.toLowerCase() === correoNormalizado.split('@')[0])) return setPasswordError('La contraseña no puede ser tu correo.');
              const nombreNormalizado = String(user?.nombre || '').replace(/\s+/g, '').toLowerCase();
              if (nombreNormalizado && nueva.toLowerCase() === nombreNormalizado) return setPasswordError('La contraseña no puede ser tu nombre.');
              if (nueva !== confirmar) return setPasswordError('Las contraseñas no coinciden.');
              if (nueva === actual) return setPasswordError('La nueva contraseña debe ser distinta a la actual.');
              setPasswordSaving(true);
              try { const res = await fetchAutenticado(`${API_URL}/perfil/contrasena`, { method: 'PUT', headers: { Accept: 'application/json', 'Content-Type': 'application/json', Authorization: `Bearer ${token}` }, body: JSON.stringify({ contrasena_actual: actual, contrasena: nueva }) }); const json = await res.json(); if (!res.ok) throw new Error(json.mensaje || json.message || 'No se pudo cambiar la contraseña.'); setPasswordVisible(false); Alert.alert('GEOCOM', 'Contraseña actualizada.'); }
              catch (e: any) { setPasswordError(e.message); } finally { setPasswordSaving(false); }
            }}>{passwordSaving ? <ActivityIndicator color={colors.blanco} /> : <Text style={styles.confirmText}>Guardar</Text>}</TouchableOpacity></View>
          </View></ScrollView>
        </KeyboardAvoidingView>
      </Modal>
      <Modal visible={logoutVisible} transparent animationType="fade" onRequestClose={() => setLogoutVisible(false)}><View style={styles.modalBackdrop}><View style={styles.confirmCard}><Text style={styles.modalTitle}>Cerrar sesión</Text><Text style={styles.infoSub}>¿Estás seguro de que deseas cerrar sesión?</Text><View style={styles.modalActions}><TouchableOpacity style={styles.cancelButton} onPress={() => setLogoutVisible(false)}><Text style={styles.cancelText}>Cancelar</Text></TouchableOpacity><TouchableOpacity style={styles.confirmButton} onPress={() => { setLogoutVisible(false); onLogout(); }}><Text style={styles.confirmText}>Cerrar sesión</Text></TouchableOpacity></View></View></View></Modal>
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
  backBtn: { marginRight: 8, padding: 4 },
  topHeaderTitle: { fontSize: 18, fontWeight: '700', color: colors.blanco },
  body: { flex: 1, padding: 20 },
  bodyContent: { flexGrow: 1, paddingBottom: 12 },
  avatar: { width: 72, height: 72, borderRadius: 36, backgroundColor: colors.marca, justifyContent: 'center', alignItems: 'center', alignSelf: 'center', marginBottom: 12 },
  avatarText: { color: colors.blanco, fontSize: 24, fontWeight: '700' },
  card: {
    backgroundColor: colors.blanco,
    borderRadius: 16,
    padding: 16,
    borderWidth: 1,
    borderColor: colors.borde,
  },
  rolBadge: {
    alignSelf: 'flex-start',
    backgroundColor: colors.abiertaFondo,
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 10,
  },
  rolText: { color: colors.abierta, fontSize: 11, fontWeight: '700' },
  nombre: { fontSize: 20, fontWeight: '700', color: colors.textoPrincipal, marginTop: 12 },
  correo: { fontSize: 14, color: colors.textoSecundario, marginTop: 2 },
  infoCard: {
    backgroundColor: colors.marcaClaro,
    borderRadius: 16,
    padding: 16,
    marginTop: 16,
  },
  infoTitle: { fontSize: 14, fontWeight: '700', color: colors.marcaOscuro },
  infoSub: { fontSize: 13, color: colors.textoSecundario, marginTop: 4 },
  detailLabel: { fontSize: 12, color: colors.textoSecundario, marginTop: 12 },
  detailValue: { fontSize: 15, color: colors.textoPrincipal, fontWeight: '600', marginTop: 2 },
  btnPassword: { backgroundColor: colors.blanco, borderWidth: 1, borderColor: colors.marca, minHeight: 48, borderRadius: 14, justifyContent: 'center', alignItems: 'center', marginTop: 16 },
  btnPasswordText: { color: colors.marca, fontWeight: '700' },
  modalBackdrop: { flex: 1, backgroundColor: '#00000066', justifyContent: 'center', padding: 20 },
  modalScroll: { flexGrow: 1, justifyContent: 'center' },
  modalCard: { backgroundColor: colors.blanco, borderRadius: 18, padding: 20 },
  confirmCard: { backgroundColor: colors.blanco, borderRadius: 18, padding: 20 },
  modalTitle: { color: colors.textoPrincipal, fontSize: 18, fontWeight: '700', marginBottom: 16 },
  passwordInput: { minHeight: 48, borderWidth: 1, borderColor: colors.borde, borderRadius: 12, paddingHorizontal: 14, color: colors.textoPrincipal, marginBottom: 12 },
  errorText: { color: colors.vencida, marginBottom: 8 },
  modalActions: { flexDirection: 'row', justifyContent: 'flex-end', gap: 10, marginTop: 12 },
  cancelButton: { minHeight: 44, justifyContent: 'center', paddingHorizontal: 14 },
  cancelText: { color: colors.textoSecundario, fontWeight: '600' },
  confirmButton: { backgroundColor: colors.marca, minHeight: 44, borderRadius: 12, justifyContent: 'center', alignItems: 'center', paddingHorizontal: 18 },
  confirmText: { color: colors.blanco, fontWeight: '700' },
  logoutNote: {
    textAlign: 'center',
    color: colors.textoSecundario,
    fontSize: 12,
    marginBottom: 12,
  },
  btnLogout: {
    backgroundColor: colors.vencida,
    height: 50,
    borderRadius: 16,
    justifyContent: 'center',
    alignItems: 'center',
  },
  btnLogoutText: { color: colors.blanco, fontWeight: '700', fontSize: 15 },
});
