import { celExpressions } from '@/shared/process/cel-expressions';
import { tokenState } from '@/shared/process/engine-kinds';
import { locate } from '@/shared/process/engine-places';
import { expressionScope } from '@/shared/process/expression';
import { initialValues } from '@/shared/process/field-initials';
import type { FieldValues } from '@/shared/process/fields';
import type { ProcessPlan } from '@/shared/process/plan';
import type { ProcessRun } from '@/shared/process/run';
import {
  runDataViews,
  type StepDataView,
} from '@/shared/process/run-data-view';

import type { Board, BoardCard } from './board';
import { planFor } from './board-processes';

interface InitialsParams {
  readonly plan: ProcessPlan;
  readonly run: ProcessRun;
}

/** Valores com que os campos de cada etapa à espera de ação começam, pelo id da ficha. */
function initialsByToken(
  params: InitialsParams,
): Readonly<Record<string, FieldValues>> {
  const { plan, run } = params;
  const data = run.data ?? {};
  const initials: Record<string, FieldValues> = {};
  for (const token of run.tokens) {
    const place = locate({ plan, stepRef: token.stepRef });
    if (place === undefined || tokenState(token) !== 'pending') {
      continue;
    }
    const scope = expressionScope({
      level: place.level,
      scope: place.scope,
      data,
    });
    const values = initialValues({
      expressions: celExpressions,
      fields: place.step.fields,
      scope,
    });
    if (Object.keys(values).length > 0) {
      initials[token.id] = values;
    }
  }
  return initials;
}

/** Os dados do processo do card para a tela: o que as etapas produziram e como os campos das etapas ativas começam. */
export interface ProcessData {
  readonly steps: readonly StepDataView[];
  readonly initials: Readonly<Record<string, FieldValues>>;
}

export const NO_PROCESS_DATA: ProcessData = { steps: [], initials: {} };

export interface ProcessDataParams {
  readonly board: Board;
  readonly card: BoardCard;
}

/** Dados do processo do card; vazio quando o card não tem processo ou o quadro não tem o roteiro dele. */
export function processData(params: ProcessDataParams): ProcessData {
  const { board, card } = params;
  const run = card.process;
  const plan = run === undefined ? undefined : planFor({ board, run });
  if (run === undefined || plan === undefined) {
    return NO_PROCESS_DATA;
  }
  return {
    steps: runDataViews({ plan, data: run.data ?? {} }),
    initials: initialsByToken({ plan, run }),
  };
}
