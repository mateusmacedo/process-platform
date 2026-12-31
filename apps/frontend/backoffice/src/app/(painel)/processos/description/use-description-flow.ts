import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react';

import type {
  SuggestionAnswer,
  SuggestionQuestion,
} from '@/shared/api/assistance-contract';
import { toPartContent } from '@/shared/api/assistance-contract-readers';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { useSuggestion } from '@/shared/hooks/use-suggestion';

import { payloadOfText } from '../document-payload';
import { graphAt } from '../model/subprocess';
import type { DraftState } from '../use-draft';
import type { ProcessEditorState } from '../use-process-editor';
import { canvasPreviewOf } from './canvas-preview';
import type { DescriptionSession } from './description-session';
import { isStaleProposal, type ProposalBaseline } from './model/stale-proposal';
import { useApplyProposal } from './use-apply-proposal';
import { useGuardedRequest } from './use-guarded-request';
import { usePreviewMaterialization } from './use-preview-materialization';
import { useProposalSelection } from './use-proposal-selection';
import type { ResumedRequest } from './use-resumable-description';

const WORKING_PHASES: ReadonlySet<string> = new Set([
  'sending',
  'queued',
  'reading',
  'consulting',
  'assembling',
  'checking',
]);

export interface DescriptionFlowParams {
  readonly session: DescriptionSession;
  readonly editor: ProcessEditorState;
  readonly draft: DraftState;
}

/** O pedido, a prévia, as perguntas e o que a pessoa faz com a proposta. */
export function useDescriptionFlow({
  session,
  editor,
  draft,
}: DescriptionFlowParams) {
  const suggestion = useSuggestion({ workspaceId: session.workspaceId });
  const [text, setText] = useState('');
  const [answers, setAnswers] = useState<readonly SuggestionAnswer[]>([]);
  const [round, setRound] = useState<readonly SuggestionAnswer[]>([]);
  const [baseline, setBaseline] = useState<ProposalBaseline | null>(null);
  const [obsolete, setObsolete] = useState(false);
  const [stopping, setStopping] = useState(false);
  const { phase, parts, suggestionId } = suggestion;
  const working = WORKING_PHASES.has(phase);
  const selection = useProposalSelection(parts);
  const { excluded, choices } = selection;
  const preview = usePreviewMaterialization({
    document: editor.document,
    parts,
    levelPath: editor.path,
    createId: editor.createId,
    excluded,
    choices,
  });
  const { full, chosen } = preview;
  const changed = full.document !== editor.document || full.pending.length > 0;
  const hasProposal = !obsolete && changed;

  const current: ProposalBaseline = {
    revisionNumber: session.revisionNumber(),
    editorChange: editor.editorChange,
    levelPath: editor.path,
  };
  const latest = useRef(current);
  latest.current = current;

  const questions: readonly SuggestionQuestion[] = useMemo(
    () => parts.flatMap((part) => toPartContent(part.content).openQuestions),
    [parts],
  );
  const asking =
    phase === 'ready' && !suggestion.partial && round.length < questions.length;
  const question = asking ? questions[round.length] : undefined;

  const tracking = useAbandonReport({
    action: 'create_process',
    value: hasProposal,
    pristine: false,
  });

  const forget = () => {
    guard.drop();
    if (working) {
      void suggestion.cancel();
    }
    suggestion.reset();
    setBaseline(null);
    setStopping(false);
    outcome.reset();
    selection.reset();
    setRound([]);
  };

  const discardAsObsolete = () => {
    outcome.resolve({ resolution: 'obsolete' });
    forget();
    setObsolete(true);
  };

  const ask = (sent: readonly SuggestionAnswer[]) => {
    preview.startRound();
    forget();
    setObsolete(false);
    if (text.trim() === '') {
      return;
    }
    setAnswers(sent);
    setBaseline(latest.current);
    const { revisionNumber, editorChange, levelPath } = latest.current;
    const document = draft.hasChanges ? payloadOfText(draft.text) : null;
    const guarded = {
      processId: session.processId,
      draftRevision: revisionNumber,
      levelPath,
      unsaved: draft.hasChanges,
    };
    void suggestion.request(
      {
        intent: 'describeProcess',
        text,
        answers: sent,
        base: {
          processId: session.processId,
          draftRevision: revisionNumber,
          editorChange,
          levelPath,
        },
        ...(document === null ? {} : { document }),
      },
      (idempotencyKey) => guard.keep({ ...guarded, idempotencyKey }),
    );
  };

  const stale =
    baseline !== null &&
    phase !== 'idle' &&
    isStaleProposal({ requested: baseline, current });
  const dropStale = useEffectEvent(discardAsObsolete);
  useEffect(() => {
    if (stale) {
      dropStale();
    }
  }, [stale]);

  const outcome = useApplyProposal({
    session,
    editor,
    phase,
    suggestionId,
    baseline,
    latest,
    proposed: chosen.document,
    partial: excluded.length > 0,
    onObsolete: discardAsObsolete,
    onApplied: () => {
      tracking.succeeded();
      close();
    },
  });

  // WHY: o desenho não salvo não sobrevive ao recarregar; a proposta feita sobre ele nasce obsoleta.
  const resumeRequest = (resumed: ResumedRequest) => {
    setBaseline({
      revisionNumber: resumed.draftRevision,
      editorChange: resumed.unsaved ? -1 : editor.editorChange,
      levelPath: resumed.levelPath,
    });
    void suggestion.resume(resumed.suggestionId);
  };
  const guard = useGuardedRequest({
    session,
    suggestionId,
    onResume: resumeRequest,
  });

  const answer = (given: string) => {
    if (question === undefined) {
      return;
    }
    const answered = [...round, { question: question.question, answer: given }];
    if (answered.length < questions.length) {
      setRound(answered);
      return;
    }
    ask([...answers, ...answered]);
  };

  const close = () => {
    forget();
    session.onClose();
  };

  const discard = () => {
    if (phase === 'ready' && hasProposal) {
      outcome.resolve({ resolution: 'discarded' });
    }
    tracking.succeeded();
    close();
  };

  const canvas = useMemo(
    () =>
      hasProposal
        ? canvasPreviewOf({
            document: chosen.document,
            levelPath: editor.path,
            proposedIds: chosen.origins.map((origin) => origin.id),
          })
        : null,
    [hasProposal, chosen, editor.path],
  );

  const blockName = (nodeId: string) => {
    const level = graphAt({ root: editor.document.graph, path: editor.path });
    const node = level?.nodes.find((item) => item.id === nodeId);
    return node?.data.label ?? nodeId;
  };

  return {
    suggestion,
    text,
    setText,
    working,
    stopping,
    obsolete,
    problem: outcome.problem,
    applying: outcome.applying,
    full,
    chosen,
    document: editor.document,
    levelPath: editor.path,
    blockName,
    removed: preview.removed,
    canvas,
    hasProposal,
    dropped: selection.dropped,
    excluded,
    choices,
    question,
    questionNumber: round.length + 1,
    questionCount: questions.length,
    checked: outcome.checked,
    lost: outcome.lost,
    setIncluded: selection.setIncluded,
    choose: selection.choose,
    answer,
    ask: () => ask(answers),
    start: () => ask([]),
    stop: () => {
      setStopping(true);
      void suggestion.stop();
    },
    cancel: forget,
    discard,
    apply: outcome.apply,
  };
}

export type DescriptionFlow = ReturnType<typeof useDescriptionFlow>;
