'use client';

import {
  type Dispatch,
  type RefObject,
  type SetStateAction,
  useEffect,
  useEffectEvent,
} from 'react';
import type { ApiError } from '@/shared/api/api-result';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import type { SuggestionPart } from '@/shared/api/assistance-contract';
import {
  assistanceErrorMessage,
  isAssistanceDisabled,
} from '@/shared/api/assistance-errors';

import { type Tracked, withReading } from './suggestion-tracking';
import { useRealtime } from './use-realtime';

/** O prazo de 2 minutos da sugestão no serviço, mais 10 s: depois dele o painel para de reler sozinho. */
export const POLL_LIMIT_MS = 130_000;
/** A folga depois do prazo que o serviço informa, e a espera mínima quando o relógio do navegador já o passou. */
const DEADLINE_MARGIN_MS = 10_000;
const POLL_DELAYS_MS = [1_000, 2_000, 4_000, 8_000, 10_000] as const;
const ENDED_STATUSES: ReadonlySet<number> = new Set([403, 404]);

export interface FollowTarget {
  readonly id: string;
  readonly workspaceId: string;
}

export interface Following {
  readonly id: string;
  readonly workspaceId: string;
  readonly received: Map<number, SuggestionPart>;
  startedAt: number;
  delivered: number;
  reading: boolean;
  again: boolean;
}

export type UpdateTracked = Dispatch<SetStateAction<Tracked>>;
interface ReadingParams {
  readonly api: AssistanceApi;
  readonly following: RefObject<Following | null>;
  readonly setTracked: UpdateTracked;
  /** Encerra o pedido que o serviço invalidou ao desligar a operação assistida. */
  readonly end: (error: ApiError) => void;
}

export function newFollowing({ id, workspaceId }: FollowTarget): Following {
  return {
    id,
    workspaceId,
    received: new Map(),
    startedAt: Date.now(),
    delivered: 0,
    reading: false,
    again: false,
  };
}

interface ReadOnceParams extends ReadingParams {
  readonly current: Following;
}

async function readOnce(params: ReadOnceParams): Promise<void> {
  const { api, following, setTracked, end, current } = params;
  const result = await api.readSuggestion({
    workspaceId: current.workspaceId,
    suggestionId: current.id,
    afterPart: current.delivered,
  });
  if (following.current !== current) {
    return;
  }
  if (result.ok) {
    setTracked((before) => {
      const after = withReading({
        tracked: before,
        received: current.received,
        data: result.value,
      });
      current.delivered = after.parts.length;
      return after;
    });
    return;
  }
  if (isAssistanceDisabled(result.error)) {
    end(result.error);
    return;
  }
  const ended = ENDED_STATUSES.has(result.error.status ?? 0);
  setTracked((before) => ({
    ...before,
    status: ended ? 'failed' : before.status,
    errorMessage: assistanceErrorMessage(result.error),
  }));
}

// WHY: um aviso durante uma leitura pede só mais uma, para as respostas não chegarem fora de ordem.
export async function readInTurn(params: ReadingParams): Promise<void> {
  const current = params.following.current;
  if (current === null) {
    return;
  }
  if (current.reading) {
    current.again = true;
    return;
  }
  current.reading = true;
  do {
    current.again = false;
    await readOnce({ ...params, current });
  } while (current.again && params.following.current === current);
  current.reading = false;
}

interface Tracking {
  readonly tracked: Tracked;
  readonly setTracked: UpdateTracked;
  readonly read: () => Promise<void>;
}

interface LiveReadsParams extends Tracking {
  readonly workspaceId: string | undefined;
  readonly following: RefObject<Following | null>;
}

interface ConnectParams {
  readonly active: boolean;
  readonly read: () => void;
}

// WHY: o que chegou entre o pedido e a abertura do canal não gera aviso.
function useReadOnConnect({ active, read }: ConnectParams): void {
  const readNow = useEffectEvent(read);
  useEffect(() => {
    if (active) {
      readNow();
    }
  }, [active]);
}

/** Relê a cada aviso do canal e, sem o canal aberto, com espera crescente até o prazo. */
export function useLiveReads(params: LiveReadsParams): void {
  const { workspaceId, following, tracked, setTracked, read } = params;
  const pending = tracked.status === 'pending';
  const realtime = useRealtime({
    workspaceId,
    resources: ['suggestions'],
    enabled: pending,
    onChange: (change) => {
      if (change.resource.id === following.current?.id) {
        void read();
      }
    },
    onResync: () => void read(),
  });
  const connected = realtime === 'open';
  const readNow = useEffectEvent(() => void read());

  useReadOnConnect({ active: pending && connected, read: readNow });

  useEffect(() => {
    if (!pending || connected || tracked.stalled) {
      return;
    }
    let attempt = 0;
    let timer: ReturnType<typeof setTimeout>;
    const schedule = () => {
      const delay = POLL_DELAYS_MS[attempt] ?? POLL_DELAYS_MS.at(-1);
      timer = setTimeout(() => {
        attempt += 1;
        readNow();
        schedule();
      }, delay);
    };
    schedule();
    return () => clearTimeout(timer);
  }, [pending, connected, tracked.stalled]);

  useEffect(() => {
    if (!pending || tracked.stalled) {
      return;
    }
    const wait = waitUntilStall({
      deadline: tracked.deadline,
      startedAt: following.current?.startedAt ?? Date.now(),
    });
    const timer = setTimeout(() => {
      readNow();
      setTracked((before) => ({ ...before, stalled: true }));
    }, wait);
    return () => clearTimeout(timer);
  }, [pending, tracked.stalled, tracked.deadline, following, setTracked]);
}

interface StallParams {
  readonly deadline: string | undefined;
  readonly startedAt: number;
}

// WHY: o prazo é do relógio do servidor; o teto contado no navegador limita o efeito de um relógio adiantado ou
// atrasado.
function waitUntilStall({ deadline, startedAt }: StallParams): number {
  const now = Date.now();
  const ceiling = startedAt + POLL_LIMIT_MS - now;
  const due = Date.parse(deadline ?? '');
  if (Number.isNaN(due)) {
    return ceiling;
  }
  const announced = Math.max(due - now, 0) + DEADLINE_MARGIN_MS;
  return Math.min(announced, Math.max(ceiling, DEADLINE_MARGIN_MS));
}
