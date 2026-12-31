import { useEffect, useEffectEvent, useRef, useState } from 'react';
import type { ApiError } from '@/shared/api/api-result';
import type { SuggestionResolutionBody } from '@/shared/api/assistance-contract';
import {
  assistanceErrorMessage,
  isAssistanceDisabled,
} from '@/shared/api/assistance-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { createIntentKeys } from '@/shared/hooks/use-intent-key';

import type { EditorDocument } from '../editor-document';
import type { ProcessDocument } from '../model/document';
import { toProcessGraph } from '../process-graph';
import type { ProcessEditorState } from '../use-process-editor';
import type { DescriptionSession } from './description-session';
import { isStaleProposal, type ProposalBaseline } from './model/stale-proposal';
import { unknownProperties } from './model/unknown-properties';

const NO_PROBLEM = '';
const UNCHECKED_DRAFT = 'Não foi possível conferir o rascunho no servidor.';
const UNCHECKED_VALIDATION =
  'A validação não respondeu. Tente aplicar de novo.';

export interface ApplyProposalParams {
  readonly session: DescriptionSession;
  readonly editor: ProcessEditorState;
  readonly phase: string;
  readonly suggestionId: string | null;
  /** A base do pedido em curso. */
  readonly baseline: ProposalBaseline | null;
  /** A base de agora, lida depois de cada espera. */
  readonly latest: { readonly current: ProposalBaseline };
  /** A proposta com a seleção da pessoa. */
  readonly proposed: ProcessDocument;
  readonly partial: boolean;
  readonly onObsolete: () => void;
  /** A operação assistida foi desligada com a proposta na tela. */
  readonly onDisabled: (error: ApiError) => void;
  readonly onApplied: () => void;
  /** Como a proposta entra no documento do editor; sem ele, substitui o documento inteiro. */
  readonly toEditor?: (change: EditorChange) => EditorDocument;
}

export interface EditorChange {
  readonly current: EditorDocument;
  readonly proposed: ProcessDocument;
}

interface ServerCheck {
  readonly suggestionId: string;
  readonly lost: boolean;
}

/** O `EditorDocument` do documento materializado, no formato do React Flow. */
export function editorDocumentOf({
  proposed,
}: Pick<EditorChange, 'proposed'>): EditorDocument {
  return { ...proposed, graph: toProcessGraph(proposed.graph) };
}

/**
 * Confere o rascunho no servidor, valida, aplica e registra o desfecho da sugestão.
 *
 * WHY: a sugestão é relida no aplicar porque a chave pode ter sido desligada, ou ela vencido, com a proposta na tela.
 */
export function useApplyProposal({
  session,
  editor,
  phase,
  suggestionId,
  baseline,
  latest,
  proposed,
  partial,
  onObsolete,
  onDisabled,
  onApplied,
  toEditor = editorDocumentOf,
}: ApplyProposalParams) {
  const api = usePanelApi().assistance;
  const [check, setCheck] = useState<ServerCheck | null>(null);
  const [problem, setProblem] = useState(NO_PROBLEM);
  const [applying, setApplying] = useState(false);
  const [keys] = useState(createIntentKeys);
  const resolved = useRef(new Set<string>());

  const resolve = (body: SuggestionResolutionBody) => {
    if (suggestionId === null || resolved.current.has(suggestionId)) {
      return;
    }
    resolved.current.add(suggestionId);
    void api.resolveSuggestion({
      workspaceId: session.workspaceId,
      suggestionId,
      idempotencyKey: keys.current(['resolve', suggestionId, body]),
      body,
    });
  };

  const checkServer = useEffectEvent(async (id: string) => {
    const server = await session.readServerDraft();
    if (server === null) {
      setProblem(UNCHECKED_DRAFT);
      return;
    }
    if (server.revisionNumber !== baseline?.revisionNumber) {
      onObsolete();
      return;
    }
    const lost = unknownProperties(server.text).length > 0;
    setCheck({ suggestionId: id, lost });
  });
  useEffect(() => {
    if (phase === 'ready' && suggestionId !== null) {
      void checkServer(suggestionId);
    }
  }, [phase, suggestionId]);

  const stillOffered = async (): Promise<boolean> => {
    if (suggestionId === null) {
      return true;
    }
    const reading = await api.readSuggestion({
      workspaceId: session.workspaceId,
      suggestionId,
      afterPart: 0,
    });
    if (!reading.ok && isAssistanceDisabled(reading.error)) {
      onDisabled(reading.error);
      return false;
    }
    if (!reading.ok) {
      setProblem(assistanceErrorMessage(reading.error));
      return false;
    }
    if (reading.value.status !== 'ready') {
      onObsolete();
      return false;
    }
    return true;
  };

  const apply = async () => {
    setApplying(true);
    setProblem(NO_PROBLEM);
    if (!(await stillOffered())) {
      setApplying(false);
      return;
    }
    const requested = baseline;
    const server = await session.readServerDraft();
    if (server === null || requested === null) {
      setProblem(UNCHECKED_DRAFT);
      setApplying(false);
      return;
    }
    if (server.revisionNumber !== requested.revisionNumber) {
      onObsolete();
      setApplying(false);
      return;
    }
    const tally = await session.validate(proposed);
    if (tally === null) {
      setProblem(UNCHECKED_VALIDATION);
      setApplying(false);
      return;
    }
    if (isStaleProposal({ requested, current: latest.current })) {
      onObsolete();
      setApplying(false);
      return;
    }
    editor.changeDocument({
      update: (current) => toEditor({ current, proposed }),
    });
    const resolution = partial ? 'partial' : 'applied';
    resolve({ resolution, validation: tally });
    onApplied();
  };

  const reset = () => {
    setCheck(null);
    setProblem(NO_PROBLEM);
  };

  return {
    resolve,
    apply,
    reset,
    problem,
    applying,
    checked: check !== null && check.suggestionId === suggestionId,
    lost: check?.lost === true,
  };
}
