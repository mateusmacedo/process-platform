import { useEffect, useRef, useState } from 'react';

import type { SuggestionResolution } from '@/shared/api/assistance-contract';
import { fieldContentOf } from '@/shared/api/assistance-field-content';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { createIntentKeys } from '@/shared/hooks/use-intent-key';
import { useSuggestion } from '@/shared/hooks/use-suggestion';

import type { RecheckResult } from './use-task-recheck';

export interface UseFieldHelpParams {
  readonly workspaceId: string;
  readonly taskId: string;
  readonly fieldId: string;
  /** O que está no campo agora. */
  readonly current: string;
  readonly recheck: (fieldId: string) => Promise<RecheckResult>;
  readonly onInsert: (value: string) => void;
}

interface ResolutionParams {
  readonly workspaceId: string;
  readonly suggestionId: string | null;
}

/** Registra o desfecho da sugestão, se houver uma. */
function useResolution({ workspaceId, suggestionId }: ResolutionParams) {
  const api = usePanelApi().assistance;
  const [keys] = useState(createIntentKeys);
  return (resolution: SuggestionResolution) => {
    if (suggestionId === null) {
      return;
    }
    void api.resolveSuggestion({
      workspaceId,
      suggestionId,
      idempotencyKey: keys.current(['resolve', suggestionId, resolution]),
      body: { resolution },
    });
  };
}

/**
 * A ajuda de um campo: pede a sugestão, relê a tarefa antes de inserir, pede confirmação para substituir o que a pessoa
 * escreveu e registra o desfecho. Nada é enviado ao processo.
 */
export function useFieldHelp(params: UseFieldHelpParams) {
  const { workspaceId, taskId, fieldId, current, recheck, onInsert } = params;
  const suggestion = useSuggestion({ workspaceId });
  const resolve = useResolution({
    workspaceId,
    suggestionId: suggestion.suggestionId,
  });
  const [instruction, setInstruction] = useState('');
  const [asked, setAsked] = useState('');
  const [notice, setNotice] = useState<string | undefined>();
  const [confirming, setConfirming] = useState(false);
  const [checking, setChecking] = useState(false);
  const latest = useRef(current);
  useEffect(() => {
    latest.current = current;
  }, [current]);
  const content = fieldContentOf(suggestion.parts);
  const ready = suggestion.phase === 'ready';

  function end(resolution: SuggestionResolution) {
    resolve(resolution);
    setConfirming(false);
    suggestion.reset();
  }

  function ask() {
    if (ready) {
      end('discarded');
    }
    setNotice(undefined);
    const text = instruction.trim();
    setAsked(text);
    void suggestion.request({
      intent: 'fillField',
      target: { taskId, fieldId },
      text,
      answers: [],
      base: { draftRevision: 0, editorChange: 0, levelPath: [] },
    });
  }

  /** Devolve verdadeiro quando o valor entrou no campo. */
  async function insert(confirmed: boolean): Promise<boolean> {
    setChecking(true);
    setNotice(undefined);
    const result = await recheck(fieldId);
    setChecking(false);
    if (result.kind === 'changed') {
      end('obsolete');
    }
    if (result.kind !== 'clear') {
      setNotice(result.reason);
      return false;
    }
    const written = latest.current;
    if (!confirmed && written.trim() !== '' && written !== content.value) {
      setConfirming(true);
      return false;
    }
    onInsert(content.value);
    end('applied');
    return true;
  }

  return {
    suggestion,
    content,
    ready,
    instruction,
    setInstruction,
    asked,
    notice,
    confirming,
    checking,
    ask,
    insert,
    discard: () => end('discarded'),
    keep: () => setConfirming(false),
  };
}
