import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react';

import type { SuggestionAnswer } from '@/shared/api/assistance-contract';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';
import { useSuggestion } from '@/shared/hooks/use-suggestion';

import { activityResultOf } from '../activity-choices';
import { useActivityChoicesContext } from '../activity-choices-context';
import { activitySource } from '../activity-switch';
import { payloadOfText } from '../document-payload';
import { graphAt } from '../model/subprocess';
import type { DraftState } from '../use-draft';
import type { ProcessEditorState } from '../use-process-editor';
import { describedLevel } from './described-level';
import type { DescriptionSession } from './description-session';
import { DESCRIPTION_WORDS } from './description-words';
import { isStaleProposal, type ProposalBaseline } from './model/stale-proposal';
import { canBecomeStale, isWorking } from './suggestion-state';
import { useApplyProposal } from './use-apply-proposal';
import { useGuardedRequest } from './use-guarded-request';
import { usePreviewDrawing } from './use-preview-drawing';
import { usePreviewMaterialization } from './use-preview-materialization';
import { useProposalSelection } from './use-proposal-selection';
import { useQuestionRounds } from './use-question-rounds';
import type { ResumedRequest } from './use-resumable-description';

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
  const [baseline, setBaseline] = useState<ProposalBaseline | null>(null);
  const [obsolete, setObsolete] = useState(false);
  const [stopping, setStopping] = useState(false);
  const { phase, parts, suggestionId } = suggestion;
  const working = isWorking(phase);
  const instructing = session.mode === 'instruct';
  const [applied, setApplied] = useState(false);
  const selection = useProposalSelection(parts);
  const { excluded, choices } = selection;
  const choicesCatalog = useActivityChoicesContext();
  const activityResult = useMemo(
    () => activityResultOf(choicesCatalog, editor.declarations),
    [choicesCatalog, editor.declarations],
  );
  const activities = useMemo(
    () => activitySource(choicesCatalog),
    [choicesCatalog],
  );
  const preview = usePreviewMaterialization({
    activities,
    activityResult,
    declarations: editor.declarations,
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

  const tracking = useAbandonReport({
    action: instructing ? 'instruct_process' : 'create_process',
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
    rounds.clearRound();
    drawing.drop();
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
    setApplied(false);
    if (text.trim() === '') {
      return;
    }
    setBaseline(latest.current);
    const { revisionNumber, editorChange, levelPath } = latest.current;
    const document = draft.hasChanges ? payloadOfText(draft.text) : null;
    const guarded = {
      processId: session.processId,
      draftRevision: revisionNumber,
      levelPath,
      unsaved: draft.hasChanges,
      mode: session.mode,
    };
    void suggestion.request(
      {
        intent: instructing ? 'changeProcess' : 'describeProcess',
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

  const answerRound = (answers: readonly SuggestionAnswer[]) => {
    ask(answers);
    drawing.carryOver();
  };

  const rounds = useQuestionRounds({
    parts,
    ready: phase === 'ready' && !suggestion.partial,
    onComplete: answerRound,
  });

  const drawing = usePreviewDrawing({
    current: editor.document,
    chosen,
    levelPath: editor.path,
    visible: hasProposal,
    complete: phase === 'ready',
    arranged: phase === 'ready' && rounds.question === undefined,
    working,
  });

  const stale =
    baseline !== null &&
    canBecomeStale({ phase, hasParts: parts.length > 0 }) &&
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
    toEditor: describedLevel(editor.path),
    onObsolete: discardAsObsolete,
    onDisabled: suggestion.end,
    onApplied: () => {
      tracking.succeeded();
      if (!instructing) {
        close();
        return;
      }
      forget();
      preview.forgetRounds();
      setText('');
      setApplied(true);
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

  const close = () => {
    forget();
    session.onClose();
  };

  const giveUp = () => {
    if (phase === 'ready' && hasProposal) {
      outcome.resolve({ resolution: 'discarded' });
    }
    tracking.succeeded();
  };

  const leave = () => {
    giveUp();
    close();
  };

  const discard = () => {
    giveUp();
    if (instructing) {
      forget();
      preview.forgetRounds();
    } else {
      close();
    }
  };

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
    canvas: drawing.canvas,
    hasProposal,
    dropped: selection.dropped,
    excluded,
    choices,
    question: rounds.question,
    questionNumber: rounds.number,
    questionCount: rounds.count,
    checked: outcome.checked,
    lost: outcome.lost,
    setIncluded: selection.setIncluded,
    choose: selection.choose,
    answer: rounds.answer,
    ask: () => ask(rounds.answers),
    start: () => {
      rounds.startOver();
      ask([]);
    },
    stop: () => {
      setStopping(true);
      void suggestion.stop();
    },
    cancel: forget,
    discard,
    leave,
    instructing,
    applied,
    words: DESCRIPTION_WORDS[session.mode],
    apply: outcome.apply,
  };
}

export type DescriptionFlow = ReturnType<typeof useDescriptionFlow>;
