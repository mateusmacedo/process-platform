import { useCallback, useEffect, useMemo, useState } from 'react';

import type { ProcessApi } from '@/shared/api/process-api';
import type { VersionSummary } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';
import { createIntentKeys } from '@/shared/hooks/use-intent-key';

/** As versões publicadas de um processo, como a janela de versões as mostra. */
export type VersionsReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly versions: readonly VersionSummary[] };

/** A API do serviço de processos e o espaço de trabalho em que a página está; `null` sem API ou sem espaço. */
export interface ProcessSource {
  readonly api: ProcessApi;
  readonly workspaceId: string;
}

export interface UseProcessVersionsParams {
  readonly source: ProcessSource | null;
  readonly processId: string;
}

export interface ProcessVersions {
  readonly reading: VersionsReading;
  /** Lê de novo, depois de uma leitura que falhou. */
  readonly retry: () => void;
  /** Tira a versão de novos inícios; devolve o motivo da recusa em PT-BR, ou `null` quando foi feito. */
  readonly deactivate: (version: number) => Promise<string | null>;
}

const LOADING: VersionsReading = { kind: 'loading' };

function deactivated(version: number) {
  return (item: VersionSummary): VersionSummary =>
    item.number === version ? { ...item, active: false } : item;
}

/**
 * Lê as versões do processo quando a janela abre, e de novo a pedido, se a leitura falhou. A leitura recomeça quando o
 * espaço, o processo ou a nova tentativa muda.
 */
export function useProcessVersions(
  params: UseProcessVersionsParams,
): ProcessVersions {
  const { source, processId } = params;
  const [state, setState] = useState<VersionsReading>(LOADING);
  const [attempt, setAttempt] = useState(0);
  const [keys] = useState(createIntentKeys);

  const reading = useMemo(
    () => ({ source, processId, attempt }),
    [source, processId, attempt],
  );

  useEffect(() => {
    const { source: from, processId: id } = reading;
    if (from === null) {
      return;
    }
    let cancelled = false;
    setState(LOADING);
    void from.api
      .listVersions({ workspaceId: from.workspaceId, processId: id })
      .then((result) => {
        if (cancelled) {
          return;
        }
        setState(
          result.ok
            ? { kind: 'ready', versions: result.value }
            : { kind: 'failed', message: processErrorMessage(result.error) },
        );
      });
    return () => {
      cancelled = true;
    };
  }, [reading]);

  const retry = useCallback(() => setAttempt((value) => value + 1), []);

  const deactivate = useCallback(
    async (version: number) => {
      if (source === null) {
        return null;
      }
      const { api, workspaceId } = source;
      const target = { workspaceId, processId, version };
      const result = await api.deactivateVersion({
        ...target,
        idempotencyKey: keys.current(target),
      });
      if (!result.ok) {
        return processErrorMessage(result.error);
      }
      keys.renew();
      setState((before) =>
        before.kind === 'ready'
          ? {
              kind: 'ready',
              versions: before.versions.map(deactivated(version)),
            }
          : before,
      );
      return null;
    },
    [source, processId, keys],
  );

  return { reading: state, retry, deactivate };
}
