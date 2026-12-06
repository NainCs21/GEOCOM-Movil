import React, { useState } from 'react';
import {
  View,
  Text,
  TextInput,
  TouchableOpacity,
  StyleSheet,
  ScrollView,
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Image,
  Pressable,
  useWindowDimensions,
} from 'react-native';
import Svg, { Path } from 'react-native-svg';
import { colors } from '../theme/colors';
import AppIcon from '../components/AppIcon';

interface Props {
  correo: string;
  setCorreo: (v: string) => void;
  password: string;
  setPassword: (v: string) => void;
  onLogin: () => void;
  loading: boolean;
  sessionMessage?: string | null;
}

export default function LoginScreen({
  correo,
  setCorreo,
  password,
  setPassword,
  onLogin,
  loading,
  sessionMessage,
}: Props) {
  const [verPass, setVerPass] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);
  const { width } = useWindowDimensions();

  const handlePress = () => {
    if (!correo.trim() || !password.trim()) {
      setLocalError('Completa correo y contraseña.');
      return;
    }
    setLocalError(null);
    onLogin();
  };

  return (
    <KeyboardAvoidingView
      style={{ flex: 1, backgroundColor: colors.fondo }}
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
    >
      <View style={styles.page}>
        <Svg width={width} height={340} viewBox="0 0 360 340" preserveAspectRatio="none" style={styles.wave}>
          <Path fill={colors.marca} d="M0 0h352v340H0z" />
          <Path fill={colors.loginOscuro} d="M0 0h275c10 50 25 90-25 150-50 55-130 90-190 150L0 335z" />
          <Path fill={colors.loginVioletaClaro} d="M352 92c-27 3-52 18-70 38 28-2 53 5 70 20z" />
          <Path fill={colors.loginVioleta} d="M0 125c45-30 85-30 130-41-40 31-90 66-130 131z" />
          <Path fill={colors.loginLavanda} d="M0 0h258c-6 30-32 50-68 62C130 85 50 80 0 132z" />
          <Path fill={colors.loginLavandaClara} d="M352 118c-52 4-94 30-124 64-38 40-88 66-128 76C60 272 25 300 0 335h352z" />
          <Path fill={colors.loginFondo} d="M0 340v-40c18-38 48-84 98-114 52-28 152-14 254-36v190z" />
        </Svg>
        <ScrollView contentContainerStyle={styles.scroll} keyboardShouldPersistTaps="handled">
          <View style={styles.logoCard}>
            <Image source={require('../../assets/logo_gestcom.png')} style={styles.logo} resizeMode="contain" accessibilityLabel="GESTCOM" />
          </View>

        {sessionMessage && (
          <View style={styles.sessionBanner}>
            <Text style={styles.sessionBannerText}>{sessionMessage}</Text>
          </View>
        )}

        <Text style={styles.loginTitle}>Bienvenido</Text>
        <Text style={styles.subtitle}>Inicia sesión para continuar</Text>

          <View style={styles.inputRow}>
            <AppIcon name="mail" size={21} color={colors.loginIcono} />
            <TextInput style={styles.input} placeholder="nombre@empresa.com" placeholderTextColor={colors.loginHint}
              keyboardType="email-address" autoCapitalize="none" autoCorrect={false} maxLength={254}
              value={correo} onChangeText={setCorreo} />
          </View>

        <View style={styles.passWrapper}>
          <AppIcon name="lock" size={21} color={colors.loginIcono} />
          <TextInput style={styles.passInput} placeholder="Tu contraseña" placeholderTextColor={colors.loginHint}
            secureTextEntry={!verPass} maxLength={128} value={password} onChangeText={setPassword} />
          <TouchableOpacity accessibilityRole="button" accessibilityLabel={verPass ? 'Ocultar contraseña' : 'Mostrar contraseña'}
            onPress={() => setVerPass(!verPass)} style={styles.eyeBtn}>
            <AppIcon name={verPass ? 'eyeOff' : 'eye'} size={21} color={colors.loginHint} />
          </TouchableOpacity>
        </View>

        <Pressable onPress={() => setLocalError('Contacta al administrador para recuperar tu acceso.')} style={styles.forgotWrap}>
          <Text style={styles.forgotText}>¿Olvidaste tu contraseña?</Text>
        </Pressable>

        <TouchableOpacity
          style={[styles.btnIngresar, loading && { opacity: 0.7 }]}
          onPress={handlePress}
          disabled={loading}
        >
          <Text style={styles.btnIngresarText}>Iniciar sesión</Text>
        </TouchableOpacity>

        {loading && <ActivityIndicator color={colors.marca} style={{ marginTop: 16 }} />}

        {localError && <Text style={styles.errorText}>{localError}</Text>}

          <Text style={styles.helpText}>Si no puedes ingresar, contacta al administrador.</Text>
          <Text style={styles.exclusiveText}>Acceso exclusivo para personal autorizado.</Text>
        </ScrollView>
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  page: { flex: 1, backgroundColor: colors.loginFondo },
  wave: { position: 'absolute', top: 0, left: 0 },
  scroll: { flexGrow: 1, paddingHorizontal: 24, paddingBottom: 28 },
  logoCard: { alignSelf: 'center', width: 132, height: 132, marginTop: 92, borderRadius: 24,
    backgroundColor: colors.blanco, alignItems: 'center', justifyContent: 'center', elevation: 4,
    shadowColor: '#000', shadowOpacity: 0.15, shadowRadius: 8, shadowOffset: { width: 0, height: 3 } },
  logo: { width: 108, height: 108 },
  sessionBanner: {
    backgroundColor: colors.vencidaFondo,
    borderRadius: 12,
    padding: 12,
    marginTop: 16,
  },
  sessionBannerText: { color: colors.vencida, fontSize: 13, fontWeight: '600', textAlign: 'center' },
  loginTitle: { fontSize: 32, fontWeight: '700', color: colors.loginTitulo, marginTop: 26 },
  subtitle: { fontSize: 15, color: colors.loginTexto, marginTop: 4 },
  inputRow: { minHeight: 56, flexDirection: 'row', alignItems: 'center', gap: 12, backgroundColor: colors.loginCampo,
    borderColor: colors.loginBorde, borderWidth: 1, borderRadius: 16, paddingHorizontal: 16, marginTop: 28 },
  input: {
    backgroundColor: colors.loginCampo,
    borderWidth: 1,
    borderColor: colors.loginBorde,
    borderRadius: 16,
    padding: 12,
    fontSize: 16,
    color: colors.loginTexto,
    minHeight: 54,
    flex: 1,
  },
  passWrapper: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: colors.loginCampo,
    borderWidth: 1,
    borderColor: colors.loginBorde,
    borderRadius: 16,
    marginTop: 12,
    paddingLeft: 16,
    gap: 12,
  },
  passInput: {
    flex: 1,
    paddingVertical: 12,
    fontSize: 16,
    color: colors.loginTexto,
    minHeight: 54,
  },
  eyeBtn: { paddingHorizontal: 14, paddingVertical: 10 },
  forgotWrap: { alignSelf: 'flex-end', paddingVertical: 4, marginTop: 8 },
  forgotText: {
    alignSelf: 'flex-end',
    color: colors.marca,
    fontWeight: '700',
    fontSize: 13,
    marginTop: 0,
  },
  btnIngresar: {
    backgroundColor: colors.loginBoton,
    height: 54,
    borderRadius: 16,
    justifyContent: 'center',
    alignItems: 'center',
    marginTop: 24,
  },
  btnIngresarText: { color: colors.blanco, fontSize: 16, fontWeight: '700' },
  errorText: { color: colors.vencida, textAlign: 'center', marginTop: 12, fontSize: 13 },
  exclusiveText: {
    textAlign: 'center',
    color: colors.textoSecundario,
    fontSize: 12,
    marginTop: 20,
  },
  helpText: { color: colors.loginPie, fontSize: 12, textAlign: 'center', marginTop: 20 },
});
