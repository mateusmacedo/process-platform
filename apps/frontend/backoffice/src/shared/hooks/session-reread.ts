const SESSION_REREAD_INTERVAL_MS = 60_000;

const blockedStorageMarks = new Map<string, number>();

interface RereadMark {
  readonly key: string;
  readonly now: number;
}

/** WHY: com o armazenamento bloqueado, o limite vale pela memória da aba, e quem pede a releitura não recebe erro. */
function markInMemory({ key, now }: RereadMark): boolean {
  const last = blockedStorageMarks.get(key) ?? 0;
  if (now - last < SESSION_REREAD_INTERVAL_MS) {
    return false;
  }
  blockedStorageMarks.set(key, now);
  return true;
}

/**
 * Diz se já se pode reler a sessão pelo motivo da chave, e marca a releitura: uma por minuto, para várias falhas juntas
 * ou repetidas não virarem uma rajada de leituras.
 */
export function shouldRereadSession(key: string): boolean {
  const now = Date.now();
  try {
    const last = Number(sessionStorage.getItem(key));
    if (now - last < SESSION_REREAD_INTERVAL_MS) {
      return false;
    }
    sessionStorage.setItem(key, String(now));
    return true;
  } catch {
    return markInMemory({ key, now });
  }
}
