import { CButton } from '@coreui/react';
import { useId, useState } from 'react';

import { CandidateChoices } from '@/shared/process/task-candidates-fields';
import { CheckField } from '@/shared/ui/check-field';
import type { StepCandidate } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import {
  type CandidateParts,
  type CandidateRule,
  candidateParts,
  drawnCandidates,
  NEW_RULE,
  placedRules,
} from '../model/step-candidates';
import { blockIssue } from './block-issue';
import { CandidateRuleFields, RULES_HELP } from './candidate-rule-fields';

/**
 * Os problemas de candidatos que a validação do serviço aponta no bloco, na ordem em que a tela os mostra; o do teto já
 * aparece nas listas.
 */
const CANDIDATE_CODES = [
  'empty-candidates',
  'invalid-candidates',
  'duplicate-candidates',
  'candidates-with-assignee',
] as const;

export interface StepCandidatesFieldProps {
  readonly nodeId: string;
  readonly candidates: readonly StepCandidate[];
  /** Os problemas que a validação apontou no bloco. */
  readonly issues?: readonly ProcessIssue[];
  readonly onChange: (candidates: readonly StepCandidate[]) => void;
}

interface CandidateRulesProps {
  readonly nodeId: string;
  readonly candidates: readonly StepCandidate[];
  readonly issues: readonly ProcessIssue[];
  readonly onChange: (rules: readonly CandidateRule[]) => void;
}

/** Os candidatos que a execução procura no diretório do espaço quando a tarefa abre. */
function CandidateRules({
  nodeId,
  candidates,
  issues,
  onChange,
}: Readonly<CandidateRulesProps>) {
  const placed = placedRules(candidates);
  const rules = placed.map(({ rule }) => rule);
  return (
    <>
      {placed.map((each, index) => (
        <CandidateRuleFields
          key={each.position}
          nodeId={nodeId}
          placed={each}
          issues={issues}
          onChange={(rule) => onChange(rules.with(index, rule))}
          onRemove={() => onChange(rules.toSpliced(index, 1))}
        />
      ))}
      {placed.length > 0 ? <p className="form-text">{RULES_HELP}</p> : null}
      <CButton
        type="button"
        color="primary"
        variant="outline"
        size="sm"
        className="mb-2"
        onClick={() => onChange([...rules, NEW_RULE])}
      >
        Adicionar candidato por regra
      </CButton>
    </>
  );
}

const NO_ISSUES: readonly ProcessIssue[] = [];

/**
 * Quem pode assumir a tarefa da etapa: pessoas, papéis, grupos, cargos e unidades do espaço, o responsável do cartão e
 * quem uma regra acha no diretório.
 *
 * WHY: o candidato que o espaço não tem mais fica nas listas enquanto o painel estiver aberto, para quem desenha ver o
 * que falta e poder tirá-lo.
 */
export function StepCandidatesField({
  nodeId,
  candidates,
  issues = NO_ISSUES,
  onChange,
}: Readonly<StepCandidatesFieldProps>) {
  const cardId = useId();
  const parts = candidateParts(candidates);
  const { listed, cardAssignee, rules } = parts;
  const [initial] = useState(listed);
  const problems = CANDIDATE_CODES.flatMap(
    (code) => blockIssue({ issues, code, nodeId }) ?? [],
  );

  function change(changed: Partial<CandidateParts>) {
    onChange(drawnCandidates({ ...parts, ...changed }));
  }

  return (
    <fieldset className="mb-3">
      <legend className="fs-6">Quem pode assumir</legend>
      <CheckField
        id={cardId}
        className="mb-3"
        label="O responsável do cartão"
        checked={cardAssignee}
        onChange={(checked) => change({ cardAssignee: checked })}
      />
      <CandidateChoices
        chosen={listed}
        current={[...initial, ...listed]}
        chosenElsewhere={rules.length + (cardAssignee ? 1 : 0)}
        onChange={(chosen) => change({ listed: chosen })}
      />
      <CandidateRules
        nodeId={nodeId}
        candidates={candidates}
        issues={issues}
        onChange={(changed) => change({ rules: changed })}
      />
      {problems.map((issue) => (
        <p key={issue.key} role="alert" className="small text-danger mb-2">
          {issue.message}
        </p>
      ))}
    </fieldset>
  );
}
