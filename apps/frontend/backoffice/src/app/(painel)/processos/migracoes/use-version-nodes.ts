import { useCallback, useEffect, useRef, useState } from 'react';
import { processErrorMessage } from '@/shared/api/process-errors';
import type { ProcessSource } from '../use-process-versions';
import { type NodeOption, nodesOfDocument } from './version-nodes';

export type VersionNodesReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | {
      readonly kind: 'ready';
      readonly origin: readonly NodeOption[];
      readonly target: readonly NodeOption[];
    };

export interface UseVersionNodesParams {
  readonly source: ProcessSource | null;
  readonly processId: string;
  readonly fromVersion: number;
  readonly toVersion: number;
}

export interface VersionNodes {
  readonly reading: VersionNodesReading;
  readonly retry: () => void;
}

/**
 * Os nós da versão de origem e da de destino, lidos do serviço de processos. Uma resposta que chega depois de uma
 * leitura mais nova é descartada.
 */
export function useVersionNodes(params: UseVersionNodesParams): VersionNodes {
  const { source, processId, fromVersion, toVersion } = params;
  const [reading, setReading] = useState<VersionNodesReading>({
    kind: 'loading',
  });
  const latest = useRef(0);
  const api = source?.api ?? null;
  const workspaceId = source?.workspaceId ?? null;

  const load = useCallback(() => {
    if (api === null || workspaceId === null) {
      return;
    }
    latest.current += 1;
    const mine = latest.current;
    setReading({ kind: 'loading' });
    const read = (version: number) =>
      api.readVersion({ workspaceId, processId, version });
    void Promise.all([read(fromVersion), read(toVersion)]).then(
      ([origin, target]) => {
        if (mine !== latest.current) {
          return;
        }
        if (!origin.ok) {
          setReading({
            kind: 'failed',
            message: processErrorMessage(origin.error),
          });
          return;
        }
        if (!target.ok) {
          setReading({
            kind: 'failed',
            message: processErrorMessage(target.error),
          });
          return;
        }
        setReading({
          kind: 'ready',
          origin: nodesOfDocument(origin.value.document),
          target: nodesOfDocument(target.value.document),
        });
      },
    );
  }, [api, workspaceId, processId, fromVersion, toVersion]);

  useEffect(() => {
    load();
  }, [load]);

  return { reading, retry: load };
}
