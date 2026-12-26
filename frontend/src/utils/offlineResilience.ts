const CACHE_PREFIX = "xau_offline_snap_";

export function saveOfflineSnapshot<T>(key: string, data: T): void {
  try {
    window.localStorage.setItem(`${CACHE_PREFIX}${key}`, JSON.stringify({ ts: Date.now(), data }));
  } catch {
    // Ignora limite de quota
  }
}

export function loadOfflineSnapshot<T>(key: string, maxAgeMs = 3600_000): { data: T; ageSec: number } | null {
  try {
    const raw = window.localStorage.getItem(`${CACHE_PREFIX}${key}`);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as { ts: number; data: T };
    const ageMs = Date.now() - Number(parsed.ts || 0);
    if (ageMs < 0 || ageMs > maxAgeMs) return null;
    return { data: parsed.data, ageSec: Math.round(ageMs / 1000) };
  } catch {
    return null;
  }
}
