type Listener = (message: string) => void;

let currentToken: string | null = null;
const listeners = new Set<Listener>();
let expiryDispatchedFor: string | null = null;

export function setActiveToken(token: string | null) {
  currentToken = token;
  if (!token) expiryDispatchedFor = null;
}

export function subscribeSessionExpired(listener: Listener) {
  listeners.add(listener);
  return () => { listeners.delete(listener); };
}

export async function fetchAutenticado(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
  const response = await fetch(input, init);
  if (response.status !== 401) return response;

  const url = typeof input === 'string' ? input : input instanceof URL ? input.toString() : input.url;
  if (/\/(login|logout|verificar-contrasena)(\?|$)/.test(url)) return response;

  const header = new Headers(init?.headers).get('Authorization');
  const tokenUsed = header?.replace(/^Bearer\s+/i, '') || currentToken;
  if (!tokenUsed || tokenUsed !== currentToken || expiryDispatchedFor === tokenUsed) return response;

  expiryDispatchedFor = tokenUsed;
  listeners.forEach((listener) => listener('Tu sesión expiró. Inicia sesión de nuevo.'));
  return response;
}
