import React from 'react';
import { View, Text, TouchableOpacity, StyleSheet } from 'react-native';
import { colors } from '../theme/colors';
import AppIcon from './AppIcon';

interface Props {
  currentScreen: string;
  setScreen: (s: string) => void;
  rol?: string;
  unreadCount?: number;
}

const tabsByRole = {
  admin: [
    { id: 'home', icon: 'home', label: 'Inicio' },
    { id: 'solicitudes', icon: 'requests', label: 'Solicitudes' },
    { id: 'ordenes', icon: 'orders', label: 'Historial' },
    { id: 'reportes', icon: 'reports', label: 'Reportes' },
    { id: 'mas', icon: 'more', label: 'Más', badge: true },
  ],
  contabilidad: [
    { id: 'home', icon: 'home', label: 'Inicio' },
    { id: 'ordenes', icon: 'orders', label: 'Historial' },
    { id: 'notificaciones', icon: 'bell', label: 'Avisos', badge: true },
    { id: 'reportes', icon: 'reports', label: 'Reportes' },
    { id: 'perfil', icon: 'person', label: 'Perfil' },
  ],
  conductor: [
    { id: 'home', icon: 'home', label: 'Inicio' },
    { id: 'historial', icon: 'history', label: 'Mi historial' },
    { id: 'perfil', icon: 'person', label: 'Mi perfil' },
  ],
} as const;

export default function BottomNav({ currentScreen, setScreen, rol, unreadCount = 0 }: Props) {
  const role = rol === 'admin' || rol === 'conductor' ? rol : 'contabilidad';
  const tabs = tabsByRole[role];

  return (
    <View style={styles.bar}>
      {tabs.map((tab) => {
        const active = currentScreen === tab.id ||
          (tab.id === 'mas' && ['mas', 'catalogos', 'notificaciones', 'perfil'].includes(currentScreen));
        const iconColor = active ? colors.marca : colors.textoSecundario;
        return (
          <TouchableOpacity
            key={tab.id}
            accessibilityRole="button"
            accessibilityState={{ selected: active }}
            style={styles.tab}
            onPress={() => setScreen(tab.id)}
          >
            <View style={styles.iconWrap}>
              <AppIcon name={tab.icon} size={24} color={iconColor} />
              {'badge' in tab && tab.badge && unreadCount > 0 && (
                <View style={styles.badge}>
                  <Text style={styles.badgeText}>{unreadCount > 99 ? '99+' : unreadCount}</Text>
                </View>
              )}
            </View>
            <Text style={[styles.label, active && styles.labelActive]} numberOfLines={1}>{tab.label}</Text>
          </TouchableOpacity>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    flexDirection: 'row',
    backgroundColor: colors.blanco,
    borderTopWidth: 1,
    borderTopColor: colors.borde,
    paddingTop: 7,
    paddingBottom: 5,
  },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'center', minWidth: 0 },
  iconWrap: { minHeight: 25, alignItems: 'center', justifyContent: 'center' },
  label: { fontSize: 11, color: colors.textoSecundario, marginTop: 2 },
  labelActive: { color: colors.marca, fontWeight: '700' },
  badge: {
    position: 'absolute',
    top: -4,
    right: -10,
    backgroundColor: colors.vencida,
    borderRadius: 10,
    minWidth: 18,
    height: 18,
    paddingHorizontal: 4,
    justifyContent: 'center',
    alignItems: 'center',
    borderWidth: 1,
    borderColor: colors.blanco,
  },
  badgeText: { color: colors.blanco, fontSize: 9, fontWeight: '700' },
});
