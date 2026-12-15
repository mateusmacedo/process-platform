import { useEffect, useEffectEvent, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import {
  type RealtimeChange,
  type RealtimeStatus,
  resourceKey,
} from '@/shared/api/realtime-channel';
import { useRealtimeChannel } from '@/shared/api/realtime-context';

const SESSION_REREAD_STORAGE_KEY = 'bo_realtime_session_reread';
const SESSION_REREAD_INTERVAL_MS = 60_000;

export interface UseRealtimeParams {
  /** Sem workspace ativo não há o que acompanhar. */
  readonly workspaceId: string | undefined;
  /** Os recursos que a tela mostra: `board:<id>`, `card:<id>`, `run:<id>` ou `tasks:mine`. */
  readonly resources: readonly string[];
  readonly enabled?: boolean;
  /** A revisão que a tela já leu do recurso; o aviso de revisão igual ou menor é ignorado. */
  readonly knownRevision?: (key: string) => number | undefined;
  /** Um recurso da tela mudou para uma revisão que a tela ainda não leu. */
  readonly onChange: (change: RealtimeChange) => void;
  /** A continuidade se perdeu ou a conexão voltou de uma queda: a tela relê tudo. */
  readonly onResync: () => void;
}

/**
 * WHY: se a conexão fecha de vez (`401`), a sessão é lida de novo, como o painel faz com a sessão vencida; o limite de
 * uma releitura por minuto evita o laço quando o fechamento tem outra causa.
 */
function shouldRereadSession(): boolean {
  const now = Date.now();
  const last = Number(sessionStorage.getItem(SESSION_REREAD_STORAGE_KEY));
  if (now - last < SESSION_REREAD_INTERVAL_MS) {
    return false;
  }
  sessionStorage.setItem(SESSION_REREAD_STORAGE_KEY, String(now));
  return true;
}

/**
 * Abre uma conexão de tempo real para os recursos da tela e fecha ao desmontar, ao trocar de workspace ou de recursos.
 * Devolve o estado da conexão, para a tela mostrar o "Reconectando…".
 */
export function useRealtime(params: UseRealtimeParams): RealtimeStatus {
  const { workspaceId, resources, enabled = true } = params;
  const channel = useRealtimeChannel();
  const session = useOptionalSession();
  const [status, setStatus] = useState<RealtimeStatus>('connecting');
  const resourcesKey = resources.join('|');

  const handleChange = useEffectEvent(
    (change: RealtimeChange, seen: Map<string, number>) => {
      const key = resourceKey(change.resource);
      const known = params.knownRevision?.(key) ?? 0;
      const last = Math.max(known, seen.get(key) ?? 0);
      if (change.resource.revision <= last) {
        return;
      }
      seen.set(key, change.resource.revision);
      params.onChange(change);
    },
  );
  const resync = useEffectEvent((seen: Map<string, number>) => {
    seen.clear();
    params.onResync();
  });
  const closed = useEffectEvent(() => {
    if (session && shouldRereadSession()) {
      session.reload();
    }
  });

  useEffect(() => {
    if (!enabled || !workspaceId || resourcesKey === '') {
      return;
    }
    const seen = new Map<string, number>();
    const subscription = channel.open({
      workspaceId,
      resources: resourcesKey.split('|'),
      listener: {
        change: (change) => handleChange(change, seen),
        reset: () => resync(seen),
        ready: ({ afterDrop }) => {
          if (afterDrop) {
            resync(seen);
          }
        },
        status: (next) => {
          setStatus(next);
          if (next === 'closed') {
            closed();
          }
        },
      },
    });
    return () => subscription.close();
  }, [channel, workspaceId, resourcesKey, enabled]);

  return status;
}
