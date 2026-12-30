import { useCallback, useRef, useState } from 'react';

import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';

import { type ComparisonView, comparisonView } from './comparison-view';
import type { ProcessSource } from './use-process-versions';

/** O lado da comparação que é o rascunho salvo; os outros lados são o número de uma versão. */
export const DRAFT_SIDE = 'draft';

/** O prefixo do lado que é uma revisão do rascunho, como `r3`. */
export const REVISION_SIDE = 'r';

export type ComparisonReading =
  | { readonly kind: 'idle' }
  | { readonly kind: 'comparing' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly view: ComparisonView };

export interface UseRevisionComparisonParams {
  readonly source: ProcessSource | null;
  readonly processId: string;
}

export interface ComparingSides {
  readonly from: string;
  readonly to: string;
}

export interface ComparisonControl {
  readonly reading: ComparisonReading;
  readonly compare: (sides: ComparingSides) => Promise<void>;
  /** Esquece o resultado, quando a pessoa muda um dos lados. */
  readonly reset: () => void;
}

const IDLE: ComparisonReading = { kind: 'idle' };

interface ReadSideParams extends UseRevisionComparisonParams {
  readonly side: string;
}

/** O desenho de um lado, de onde saem os nomes; `null` quando não deu para ler, e a tela cai para os ids. */
async function readSide(
  params: ReadSideParams,
): Promise<ProcessDocumentPayload | null> {
  const { source, processId, side } = params;
  if (source === null) {
    return null;
  }
  const { api, workspaceId } = source;
  if (side.startsWith(REVISION_SIDE)) {
    const number = Number(side.slice(REVISION_SIDE.length));
    const revision = await api.readRevision({
      workspaceId,
      processId,
      number,
    });
    return revision.ok ? revision.value.document : null;
  }
  if (side === DRAFT_SIDE) {
    const draft = await api.readDraft({ workspaceId, processId });
    return draft.ok ? draft.value.document : null;
  }
  const version = await api.readVersion({
    workspaceId,
    processId,
    version: Number(side),
  });
  return version.ok ? version.value.document : null;
}

/**
 * Compara duas revisões pelo serviço (`GET comparisons`) e lê o desenho dos dois lados só para dar nome ao que mudou.
 * Uma resposta que chega depois de uma comparação mais nova é descartada.
 */
export function useRevisionComparison(
  params: UseRevisionComparisonParams,
): ComparisonControl {
  const { source, processId } = params;
  const [reading, setReading] = useState<ComparisonReading>(IDLE);
  const latest = useRef(0);

  const compare = useCallback(
    async ({ from, to }: ComparingSides) => {
      if (source === null) {
        return;
      }
      latest.current += 1;
      const mine = latest.current;
      setReading({ kind: 'comparing' });
      const { api, workspaceId } = source;
      const [comparison, before, after] = await Promise.all([
        api.compareRevisions({ workspaceId, processId, from, to }),
        readSide({ source, processId, side: from }),
        readSide({ source, processId, side: to }),
      ]);
      if (mine !== latest.current) {
        return;
      }
      setReading(
        comparison.ok
          ? {
              kind: 'ready',
              view: comparisonView({
                comparison: comparison.value,
                from: before,
                to: after,
              }),
            }
          : { kind: 'failed', message: processErrorMessage(comparison.error) },
      );
    },
    [source, processId],
  );

  const reset = useCallback(() => {
    latest.current += 1;
    setReading(IDLE);
  }, []);

  return { reading, compare, reset };
}
