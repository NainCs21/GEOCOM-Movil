import * as SecureStore from 'expo-secure-store';
import AsyncStorage from '@react-native-async-storage/async-storage';

const SESSION_KEY = 'api_movil_sesion';

export interface StoredSession {
  token: string;
  usuario: any;
}

export async function guardarSesionSegura(sesion: StoredSession): Promise<void> {
  await SecureStore.setItemAsync(SESSION_KEY, JSON.stringify(sesion));
  // Limpiar cualquier copia antigua en AsyncStorage sin cifrar
  await AsyncStorage.removeItem(SESSION_KEY).catch(() => {});
}

export async function obtenerSesionSegura(): Promise<StoredSession | null> {
  const secureVal = await SecureStore.getItemAsync(SESSION_KEY);
  if (secureVal) {
    try {
      return JSON.parse(secureVal);
    } catch {
      return null;
    }
  }

  // Migración automática si el usuario tenía sesión previa en AsyncStorage
  const legacyVal = await AsyncStorage.getItem(SESSION_KEY);
  if (legacyVal) {
    try {
      const parsed = JSON.parse(legacyVal);
      await guardarSesionSegura(parsed);
      return parsed;
    } catch {
      return null;
    }
  }

  return null;
}

export async function eliminarSesionSegura(): Promise<void> {
  await SecureStore.deleteItemAsync(SESSION_KEY).catch(() => {});
  await AsyncStorage.removeItem(SESSION_KEY).catch(() => {});
}