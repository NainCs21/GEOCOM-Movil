import React, { useEffect, useState } from 'react';
import { KeyboardAvoidingView, Modal, Platform, StyleSheet, Text, TextInput, TouchableOpacity, View } from 'react-native';
import { colors } from '../theme/colors';

interface Props {
  visible: boolean;
  initialMonth: string;
  onClose: () => void;
  onApply: (month: string) => void;
}

export default function FiltroMesModal({ visible, initialMonth, onClose, onApply }: Props) {
  const [month, setMonth] = useState(initialMonth);
  const [error, setError] = useState('');

  useEffect(() => {
    if (visible) {
      setMonth(initialMonth);
      setError('');
    }
  }, [visible, initialMonth]);

  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onClose}>
      <KeyboardAvoidingView style={styles.overlay} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
        <View style={styles.card}>
          <Text style={styles.title}>Filtrar por mes</Text>
          <Text style={styles.description}>Ingresa el mes que deseas consultar en formato AAAA-MM.</Text>
          <TextInput
            style={styles.input}
            value={month}
            onChangeText={(value) => { setMonth(value); setError(''); }}
            placeholder="2026-12"
            keyboardType="numbers-and-punctuation"
            maxLength={7}
            autoCapitalize="none"
          />
          {!!error && <Text style={styles.error}>{error}</Text>}
          <View style={styles.actions}>
            <TouchableOpacity style={styles.cancel} onPress={onClose}><Text style={styles.cancelText}>Cancelar</Text></TouchableOpacity>
            <TouchableOpacity style={styles.apply} onPress={() => {
              const value = month.trim();
              if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(value)) {
                setError('Escribe un mes válido con el formato AAAA-MM.');
                return;
              }
              onApply(value);
              onClose();
            }}><Text style={styles.applyText}>Aplicar</Text></TouchableOpacity>
          </View>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  overlay: { flex: 1, justifyContent: 'center', padding: 24, backgroundColor: 'rgba(0,0,0,0.5)' },
  card: { backgroundColor: colors.blanco, padding: 20, borderRadius: 18 },
  title: { fontSize: 18, fontWeight: '700', color: colors.textoPrincipal },
  description: { fontSize: 13, color: colors.textoSecundario, marginTop: 8, marginBottom: 14 },
  input: { height: 48, borderWidth: 1, borderColor: colors.borde, borderRadius: 12, paddingHorizontal: 14, color: colors.textoPrincipal },
  error: { color: colors.vencida, fontSize: 12, marginTop: 8 },
  actions: { flexDirection: 'row', justifyContent: 'flex-end', alignItems: 'center', gap: 10, marginTop: 18 },
  cancel: { minHeight: 44, justifyContent: 'center', paddingHorizontal: 12 },
  cancelText: { color: colors.textoSecundario, fontWeight: '600' },
  apply: { minHeight: 44, borderRadius: 12, backgroundColor: colors.marca, justifyContent: 'center', alignItems: 'center', paddingHorizontal: 20 },
  applyText: { color: colors.blanco, fontWeight: '700' },
});
