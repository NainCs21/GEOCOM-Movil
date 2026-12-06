import React from 'react';
import Svg, { Path, Circle } from 'react-native-svg';

const paths: Record<string, string> = {
  home: 'M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z',
  requests: 'M3 5h18v2H3zM3 11h18v2H3zM3 17h18v2H3z',
  orders: 'M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H5V5h14v14zM17 12H7v-2h10zm-3 4H7v-2h7zm3-8H7V6h10z',
  reports: 'M5 9.2h3V19H5zm5.6-4.2h2.8v14h-2.8zm5.6 8H19v6h-2.8z',
  more: 'M6 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4zm12 0a2 2 0 1 0 0 4 2 2 0 0 0 0-4zm-6 0a2 2 0 1 0 0 4 2 2 0 0 0 0-4z',
  bell: 'M12 22c1.1 0 2-.9 2-2h-4c0 1.1.9 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4a1.5 1.5 0 0 0-3 0v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1z',
  person: 'M12 12a5 5 0 1 0 0-10 5 5 0 0 0 0 10zm0 2c-4.42 0-8 2.24-8 5v3h16v-3c0-2.76-3.58-5-8-5z',
  history: 'M13 3a9 9 0 0 0-9 9H1l4 4 4-4H6a7 7 0 1 1 2.05 4.95l-1.42 1.42A9 9 0 1 0 13 3zm-1 5v5l4.25 2.52.77-1.28-3.52-2.09V8z',
  eye: 'M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zm0 12.5a5 5 0 1 1 0-10 5 5 0 0 1 0 10zm0-2a3 3 0 1 0 0-6 3 3 0 0 0 0 6z',
  eyeOff: 'M2 3.27 3.28 2 22 20.72 20.73 22l-3.1-3.1A11.75 11.75 0 0 1 12 20c-5 0-9.27-3.11-11-8a13.3 13.3 0 0 1 4.18-5.43L2 3.27zM12 4c5 0 9.27 3.11 11 8a13.3 13.3 0 0 1-3.5 5.04l-2.3-2.3a5 5 0 0 0-6.94-6.94L8.2 5.74A12.3 12.3 0 0 1 12 4z',
  mail: 'M20 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4-8 5-8-5V6l8 5 8-5z',
  lock: 'M18 8h-1V6a5 5 0 0 0-10 0v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zM9 6a3 3 0 1 1 6 0v2H9zm9 14H6V10h12z',
  info: 'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm1 15h-2v-6h2zm0-8h-2V7h2z',
  camera: 'M12 12a3 3 0 1 0 0 6 3 3 0 0 0 0-6zm8-6h-3.17L15 4H9L7.17 6H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2zm-8 14a5 5 0 1 1 0-10 5 5 0 0 1 0 10z',
  calendar: 'M19 4h-1V2h-2v2H8V2H6v2H5C3.9 4 3 4.9 3 6v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 16H5V9h14z',
  pin: 'M12 2a7 7 0 0 0-7 7c0 5.25 7 13 7 13s7-7.75 7-13a7 7 0 0 0-7-7zm0 9.5A2.5 2.5 0 1 1 12 6.5a2.5 2.5 0 0 1 0 5z',
  pdf: 'M6 2h9l5 5v13c0 1.1-.9 2-2 2H6c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2zm8 1.5V8h4.5zM7 13h2.2c1.5 0 2.3.8 2.3 2s-.8 2-2.3 2H8.5v2H7zm1.5 2.7h.7c.6 0 .9-.2.9-.7s-.3-.7-.9-.7h-.7zm4-2.7h2c1.8 0 2.8 1 2.8 3s-1 3-2.8 3h-2zm1.5 4.6h.4c.9 0 1.4-.5 1.4-1.6s-.5-1.6-1.4-1.6H14z',
  add: 'M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6z',
  timer: 'M15 1H9v2h6zM11 8h2v5l4.25 2.52-.77 1.28L11 14zM12 4a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 16a7 7 0 1 1 0-14 7 7 0 0 1 0 14z',
};

export default function AppIcon({
  name,
  size = 24,
  color = '#6042A6',
}: {
  name: keyof typeof paths;
  size?: number;
  color?: string;
}) {
  return (
    <Svg width={size} height={size} viewBox="0 0 24 24" accessibilityElementsHidden>
      {name === 'history' ? (
        <>
          <Path d={paths.history} fill={color} />
        </>
      ) : name === 'bell' ? (
        <>
          <Path d={paths.bell} fill={color} />
          <Circle cx="12" cy="4" r="1" fill={color} />
        </>
      ) : (
        <Path d={paths[name]} fill={color} />
      )}
    </Svg>
  );
}
