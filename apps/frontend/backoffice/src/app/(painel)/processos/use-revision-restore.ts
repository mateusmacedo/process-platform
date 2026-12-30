import { useState } from 'react';

import { processErrorMessage } from '@/shared/api/process-errors';
import { createIntentKeys } from '@/shared/hooks/use-intent-key';

import type { DraftHistoryDialogProps } from './draft-history-dialog';
import type { RevisionHistory } from './use-revision-history';

const PRECONDITION_FAILED = 412;

const STALE_DRAFT =
  'O rascunho foi gravado por fora desta janela. A lista foi recarregada; confira e tente de novo.';

export interface UseRevisionRestoreParams
  extends Pick<DraftHistoryDialogProps, 'source' | 'processId' | 'onRestored'> {
  readonly history: RevisionHistory;
  readonly comparison: { readonly reset: () => void };
}

/** A volta a uma revisão: a confirmação pedida, o envio e o que a janela diz depois. */
export function useRevisionRestore(params: UseRevisionRestoreParams) {
  const { source, processId, history, comparison, onRestored } = params;
  const [asking, setAsking] = useState<number | null>(null);
  const [notice, setNotice] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [stale, setStale] = useState(false);
  const [keys] = useState(createIntentKeys);
  const current = history.items[0];

  async function restore(number: number) {
    if (current === undefined) {
      return;
    }
    setAsking(null);
    setNotice('');
    setProblem(null);
    setStale(false);
    const restoring = { processId, number, revisionId: current.id };
    const result = await source.api.restoreRevision({
      workspaceId: source.workspaceId,
      ...restoring,
      idempotencyKey: keys.current(restoring),
    });
    if (!result.ok) {
      const overwritten = result.error.status === PRECONDITION_FAILED;
      setStale(overwritten);
      setProblem(overwritten ? STALE_DRAFT : processErrorMessage(result.error));
      history.reload();
      return;
    }
    keys.renew();
    comparison.reset();
    await onRestored();
    history.reload();
    setNotice(`Rascunho voltou à revisão ${number}.`);
  }

  async function reloadDraft() {
    setStale(false);
    setProblem(null);
    comparison.reset();
    await onRestored();
  }

  return {
    asking,
    setAsking,
    notice,
    problem,
    stale,
    restore,
    reloadDraft,
  };
}
