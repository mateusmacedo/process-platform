import type { StepField } from '@/shared/process/fields';

import type { ProcessIssue } from './issues';
import {
  isIncomplete,
  type StepFieldProblems,
  stepFieldProblems,
} from './validation-step-fields';

export interface StepFieldReview extends StepFieldProblems {
  /** Há algo a corrigir no campo, apontado pelo painel ou pela validação do processo. */
  readonly needsReview: boolean;
}

export interface StepFieldIssueParams {
  readonly issues: readonly ProcessIssue[];
  readonly nodeId: string;
  readonly field: StepField;
}

/**
 * Os problemas que a validação do processo apontou num campo e, no grupo, em cada subcampo dele.
 *
 * NOTE: o `process` monta a chave do problema de um campo de dois jeitos, conforme a regra: `<código>:<bloco>:<campo>`
 * e `<código>:<campo>:<bloco>`.
 */
export function stepFieldIssues({
  issues,
  nodeId,
  field,
}: StepFieldIssueParams): readonly ProcessIssue[] {
  const ids = [field, ...(field.fields ?? [])].map(({ id }) => id);
  const endings = ids.flatMap((id) => [`:${nodeId}:${id}`, `:${id}:${nodeId}`]);
  return issues.filter((issue) =>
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
    const incomplete = isIncomplete(problems);
    const { field } = problems;
    const pointed = stepFieldIssues({ issues, nodeId, field }).length > 0;
    return { ...problems, needsReview: incomplete || pointed };
  });
}
