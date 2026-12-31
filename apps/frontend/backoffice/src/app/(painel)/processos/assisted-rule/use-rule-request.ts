import { useRef, useState } from 'react';

import type { SuggestionAnswer } from '@/shared/api/assistance-contract';
import type { useSuggestion } from '@/shared/hooks/use-suggestion';

import {
  isStaleProposal,
  type ProposalBaseline,
} from '../description/model/stale-proposal';
import { canBecomeStale } from '../description/suggestion-state';
import { payloadOfText } from '../document-payload';
import type { AssistedRuleScope } from './assisted-rule-scope';
import { type RuleTarget, ruleRequest } from './model/rule-target';

export interface RuleRequestParams {
  readonly scope: AssistedRuleScope;
  readonly target: RuleTarget;
  readonly suggestion: ReturnType<typeof useSuggestion>;
}

/** O texto do pedido, a base sobre a qual ele foi feito e o envio. */
export function useRuleRequest({
  scope,
  target,
  suggestion,
}: RuleRequestParams) {
  const { session, editor, draft } = scope;
  const [text, setText] = useState('');
  const [baseline, setBaseline] = useState<ProposalBaseline | null>(null);
  const current: ProposalBaseline = {
    revisionNumber: session.revisionNumber(),
    editorChange: editor.editorChange,
    levelPath: editor.path,
  };
  const latest = useRef(current);
  latest.current = current;

  const send = (answers: readonly SuggestionAnswer[]) => {
    if (text.trim() === '') {
      return;
    }
    setBaseline(latest.current);
    const { revisionNumber, editorChange, levelPath } = latest.current;
    const document = draft.hasChanges ? payloadOfText(draft.text) : null;
    void suggestion.request({
      ...ruleRequest(target),
      text,
      answers,
      base: {
        processId: session.processId,
        draftRevision: revisionNumber,
        editorChange,
        levelPath,
      },
      ...(document === null ? {} : { document }),
    });
  };

  const stale =
    baseline !== null &&
    canBecomeStale({ phase: suggestion.phase, hasParts: false }) &&
    isStaleProposal({ requested: baseline, current });

  return {
    text,
    setText,
    baseline,
    latest,
    stale,
    send,
    clearBaseline: () => setBaseline(null),
  };
}
