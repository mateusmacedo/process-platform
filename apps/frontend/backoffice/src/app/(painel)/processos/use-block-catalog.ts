import { useCallback, useEffect, useMemo, useState } from 'react';

import { processErrorMessage } from '@/shared/api/process-errors';

import { type BlockCatalog, specsOfNodeTypes } from './block-catalog';
import type { ProcessSource } from './use-process-versions';

const LOADING: BlockCatalog = { kind: 'loading' };

/**
 * Lê o catálogo de nós do serviço, uma vez por espaço de trabalho, e de novo a pedido quando a leitura falha. Sem
 * fonte, o catálogo fica em leitura.
 */
export function useBlockCatalogReading(
  source: ProcessSource | null,
): BlockCatalog {
  const [reading, setReading] = useState<BlockCatalog>(LOADING);
  const [attempt, setAttempt] = useState(0);
  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  const request = useMemo(() => ({ source, attempt }), [source, attempt]);

  useEffect(() => {
    const { source: from } = request;
    if (from === null) {
      return;
    }
    let current = true;
    setReading(LOADING);
    void from.api
      .listNodeTypes({ workspaceId: from.workspaceId })
      .then((result) => {
        if (!current) {
          return;
        }
        setReading(
          result.ok
            ? { kind: 'ready', specs: specsOfNodeTypes(result.value) }
            : {
                kind: 'failed',
                message: processErrorMessage(result.error),
                retry,
              },
        );
      });
    return () => {
      current = false;
    };
  }, [request, retry]);

  return reading;
}
