import type { StepField } from '@/shared/process/fields';

import type { ProcessIssue } from './issues';
import {
  type StepFieldProblems,
  stepFieldProblems,
} from './validation-step-fields';

export interface StepFieldReview extends StepFieldProblems {
  /** Há algo a corrigir no campo, apontado pelo painel ou pela validação do processo. */
  readonly needsReview: boolean;
}

interface FieldIssueParams {
  readonly issues: readonly ProcessIssue[];
  readonly nodeId: string;
  readonly fieldId: string;
}

/**
 * NOTE: o `process` monta a chave do problema de um campo de dois jeitos, conforme a regra: `<código>:<bloco>:<campo>`
 * e `<código>:<campo>:<bloco>`.
 */
function hasFieldIssue({ issues, nodeId, fieldId }: FieldIssueParams): boolean {
  const endings = [`:${nodeId}:${fieldId}`, `:${fieldId}:${nodeId}`];
  return issues.some((issue) =>
    endings.some((ending) => issue.key.endsWith(ending)),
  );
}

export interface ReviewStepFieldsParams {
  readonly fields: readonly StepField[];
  /** Problemas do bloco que a validação do processo apontou. */
  readonly issues: readonly ProcessIssue[];
  readonly nodeId: string;
}

/** O que falta em cada campo do bloco, na ordem da lista, com o aviso de que há algo a corrigir. */
export function reviewStepFields({
  fields,
  issues,
  nodeId,
}: ReviewStepFieldsParams): StepFieldReview[] {
  return stepFieldProblems(fields).map((problems) => {
    const incomplete = problems.name !== null || problems.lacksOptions;
    const pointed = hasFieldIssue({
      issues,
      nodeId,
      fieldId: problems.field.id,
    });
    return { ...problems, needsReview: incomplete || pointed };
  });
}
