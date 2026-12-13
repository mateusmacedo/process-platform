import { useEffect, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { RunApi } from '@/shared/api/run-api';
import type { RunData } from '@/shared/api/run-contract';

import { childActivations } from './child-wait';

const NO_CHILDREN: readonly RunData[] = [];

/** WHY: a mãe tem no máximo as filhas dos itens em curso de um "para cada" (até 10) mais as já encerradas; a leitura para na quarta página. */
const CHILD_PAGES_LIMIT = 4;

interface ReadChildrenParams {
  readonly api: RunApi;
  readonly workspaceId: string;
  readonly runId: string;
}

async function readChildren(
  params: ReadChildrenParams,
): Promise<readonly RunData[]> {
  const { api, workspaceId, runId } = params;
  const children: RunData[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < CHILD_PAGES_LIMIT; page += 1) {
    const result = await api.listChildren({ workspaceId, runId, cursor });
    if (!result.ok) {
      return children;
    }
    children.push(...result.value.items);
    if (result.value.nextCursor === null) {
      return children;
    }
    cursor = result.value.nextCursor;
  }
  return children;
}

export interface UseRunChildrenParams {
  readonly workspaceId: string;
  /** A execução mostrada; sem etapa que espera filha, a leitura nem começa. */
  readonly run: RunData | null;
}

/**
 * As execuções filhas da execução, para dizer o estado de cada uma no painel do bloco de subprocesso. Lê só quando a
 * execução tem etapa que espera uma filha, e de novo a cada leitura nova da execução (a tela relê ao voltar para a aba
 * e depois de cada pedido); a falha da leitura deixa a lista vazia, e o painel mostra só o link.
 */
export function useRunChildren(
  params: UseRunChildrenParams,
): readonly RunData[] {
  const { workspaceId, run } = params;
  const { runs: api } = usePanelApi();
  const waiting = run !== null && childActivations(run).length > 0;
  const [read, setRead] = useState<readonly RunData[]>(NO_CHILDREN);

  useEffect(() => {
    if (run === null || !waiting) {
      setRead(NO_CHILDREN);
      return;
    }
    let current = true;
    void readChildren({ api, workspaceId, runId: run.runId }).then(
      (children) => {
        if (current) {
          setRead(children);
        }
      },
    );
    return () => {
      current = false;
    };
  }, [api, workspaceId, run, waiting]);

  return waiting ? read : NO_CHILDREN;
}
