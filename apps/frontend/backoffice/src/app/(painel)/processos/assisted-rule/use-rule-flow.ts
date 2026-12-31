import { useEffect, useEffectEvent, useState } from 'react';

import type { SuggestionAnswer } from '@/shared/api/assistance-contract';
import { useSuggestion } from '@/shared/hooks/use-suggestion';

import { isWorking } from '../description/suggestion-state';
import { useApplyProposal } from '../description/use-apply-proposal';
import { useQuestionRounds } from '../description/use-question-rounds';
import type { ProcessDocument } from '../model/document';
import type { AssistedRuleScope } from './assisted-rule-scope';
import { proposedRule } from './model/proposed-rule';
import type { RuleTarget } from './model/rule-target';
import { withRuleData } from './rule-merge';
import { useCancelOnLeave } from './use-cancel-on-leave';
import { useRuleRequest } from './use-rule-request';
import { useSuggestionOutcome } from './use-suggestion-outcome';

/** O pedido e o que a resposta dele propõe para o elemento, sobre o documento de agora. */
function useRuleAnswer({
  scope,
  target,
}: Pick<RuleFlowParams, 'scope' | 'target'>) {
  const { session, editor, activityResult } = scope;
  const { workspaceId } = session;
  const suggestion = useSuggestion({ workspaceId });
  const { phase, parts, suggestionId } = suggestion;
  const working = isWorking(phase);
  useCancelOnLeave({ workspaceId, suggestionId, working });
  const ending = useSuggestionOutcome({ workspaceId, suggestionId, phase });
  const rule = proposedRule({
    document: editor.document,
    levelPath: editor.path,
    target,
    parts,
    unguaranteedData: ending?.unguaranteedData,
    activityResult,
    declarations: editor.declarations,
  });
  return { suggestion, working, ending, rule };
}

interface ApplicationParams {
  readonly scope: AssistedRuleScope;
  readonly suggestion: ReturnType<typeof useSuggestion>;
  readonly asked: ReturnType<typeof useRuleRequest>;
  readonly proposed: ProcessDocument;
  readonly onObsolete: () => void;
  readonly onApplied: () => void;
}

/** O aplicar da descrição sobre a regra, e o descarte quando o desenho muda depois do pedido. */
function useRuleApplication({
  scope,
  suggestion,
  asked,
  proposed,
  onObsolete,
  onApplied,
}: ApplicationParams) {
  const discardAsObsolete = () => {
    outcome.resolve({ resolution: 'obsolete' });
    onObsolete();
  };
  const outcome = useApplyProposal({
    session: scope.session,
    editor: scope.editor,
    phase: suggestion.phase,
    suggestionId: suggestion.suggestionId,
    baseline: asked.baseline,
    latest: asked.latest,
    proposed,
    partial: false,
    toEditor: withRuleData,
    onObsolete: discardAsObsolete,
    onDisabled: suggestion.end,
    onApplied,
  });
  const dropStale = useEffectEvent(discardAsObsolete);
  useEffect(() => {
    if (asked.stale) {
      dropStale();
    }
  }, [asked.stale]);
  return outcome;
}

type Outcome = ReturnType<typeof useApplyProposal>;

function readyToApply({ applying, checked, lost }: Outcome): boolean {
  return checked && !applying && !lost;
}

interface CommandsParams {
  readonly suggestion: ReturnType<typeof useSuggestion>;
  readonly rounds: ReturnType<typeof useQuestionRounds>;
  readonly ask: (answers: readonly SuggestionAnswer[]) => void;
  readonly forget: () => void;
  readonly onStopping: () => void;
  readonly outcome: Outcome;
  /** Há uma proposta pronta, que descartar recusa. */
  readonly proposed: boolean;
  readonly onDiscard: () => void;
}

function ruleCommands({
  suggestion,
  rounds,
  ask,
  forget,
  onStopping,
  outcome,
  proposed,
  onDiscard,
}: CommandsParams) {
  return {
    start: () => {
      rounds.startOver();
      ask([]);
    },
    askAgain: () => ask(rounds.answers),
    stop: () => {
      onStopping();
      void suggestion.stop();
    },
    cancel: forget,
    discard: () => {
      if (proposed) {
        outcome.resolve({ resolution: 'discarded' });
      }
      forget();
      onDiscard();
    },
  };
}

export interface RuleFlowParams {
  readonly scope: AssistedRuleScope;
  readonly target: RuleTarget;
  readonly onDiscard: () => void;
  readonly onApplied: () => void;
}

/** O pedido sobre um elemento, as perguntas e o que a pessoa faz com a proposta. */
export function useRuleFlow({
  scope,
  target,
  onDiscard,
  onApplied,
}: RuleFlowParams) {
  const { suggestion, working, ending, rule } = useRuleAnswer({
    scope,
    target,
  });
  const { phase, parts } = suggestion;
  const asked = useRuleRequest({ scope, target, suggestion });
  const [obsolete, setObsolete] = useState(false);
  const [stopping, setStopping] = useState(false);
  const hasProposal =
    !obsolete && rule !== undefined && rule.document !== scope.editor.document;

  const forget = () => {
    if (working) {
      void suggestion.cancel();
    }
    suggestion.reset();
    asked.clearBaseline();
    setStopping(false);
    outcome.reset();
    rounds.clearRound();
  };

  const ask = (answers: readonly SuggestionAnswer[]) => {
    forget();
    setObsolete(false);
    asked.send(answers);
  };

  const rounds = useQuestionRounds({
    parts,
    ready: phase === 'ready' && !suggestion.partial,
    onComplete: ask,
  });

  const outcome = useRuleApplication({
    scope,
    suggestion,
    asked,
    proposed: rule?.document ?? scope.editor.document,
    onObsolete: () => {
      forget();
      setObsolete(true);
    },
    onApplied,
  });

  return {
    suggestion,
    working,
    obsolete,
    stopping,
    rounds,
    rule,
    hasProposal,
    failure: ending?.failure,
    unknownData: ending?.unknownData,
    examples: ending?.examples,
    text: asked.text,
    setText: asked.setText,
    problem: outcome.problem,
    lost: outcome.lost,
    canApply:
      phase === 'ready' && ending !== undefined && readyToApply(outcome),
    apply: outcome.apply,
    ...ruleCommands({
      suggestion,
      rounds,
      ask,
      forget,
      onStopping: () => setStopping(true),
      outcome,
      proposed: phase === 'ready' && hasProposal,
      onDiscard,
    }),
  };
}

export type RuleFlow = ReturnType<typeof useRuleFlow>;
