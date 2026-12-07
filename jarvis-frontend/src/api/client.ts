const API_BASE = import.meta.env.VITE_API_BASE_URL || "";

export function getToken(): string | null {
  return localStorage.getItem("jarvis_token");
}

export function setToken(token: string | null) {
  if (token) localStorage.setItem("jarvis_token", token);
  else localStorage.removeItem("jarvis_token");
}

export async function apiRequest<T = any>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  const token = getToken();
  const headers = new Headers(options.headers || {});
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }
  if (!(options.body instanceof FormData) && !headers.has("Content-Type") && options.body) {
    headers.set("Content-Type", "application/json");
  }

  const resp = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers,
  });

  if (resp.status === 401) {
    setToken(null);
  }

  const text = await resp.text();
  let data: any = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }

  if (!resp.ok) {
    const msg =
      (data && (data.message || data.error)) ||
      `Request failed (${resp.status})`;
    throw new Error(msg);
  }
  return data as T;
}

export async function fetchAuthorizedBlobUrl(path: string): Promise<string> {
  const token = getToken();
  const resp = await fetch(`${API_BASE}${path}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!resp.ok) {
    throw new Error(`Failed to fetch file (${resp.status})`);
  }
  const blob = await resp.blob();
  return URL.createObjectURL(blob);
}

export async function downloadAuthorizedFile(path: string, fallbackFilename: string) {
  const token = getToken();
  const resp = await fetch(`${API_BASE}${path}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!resp.ok) {
    throw new Error(`Download failed (${resp.status})`);
  }
  const blob = await resp.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = fallbackFilename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 5000);
}
