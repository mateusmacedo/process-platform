import { CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import { DEFAULT_PRIORITY } from '@/shared/api/task-attributes-contract';

import type { ProcessIssue } from '../model/issues';
import { fixedPriorityOf } from '../model/task-brief-expressions';
import { PriorityOptions } from '../tarefas/priority-options';
import { ExpressionInput } from './expression-input';

const EXPRESSION = 'expression';

const PRIORITY_HELP =
  'Ajuda quem recebe a tarefa a escolher o que fazer antes. Quem distribui as tarefas pode alterá-la depois.';

/** O nível gravado ou, sem prioridade, o padrão; `undefined` quando ela é calculada. */
function writtenLevel(value: string | undefined): number | undefined {
  return value === undefined ? DEFAULT_PRIORITY : fixedPriorityOf(value);
}

export interface TaskPriorityFieldProps {
  readonly label: string;
  /** A expressão gravada no bloco; sem ela, a tarefa nasce com a prioridade padrão. */
  readonly value: string | undefined;
  /** O problema que a validação apontou na expressão. */
  readonly issue?: ProcessIssue;
  readonly onChange: (value: string | undefined) => void;
}

/**
 * A prioridade com que a tarefa nasce: um dos níveis ou uma expressão que a calcula com os dados das etapas anteriores.
 *
 * WHY: a forma fica na tela, porque o documento só tem a expressão: quem escolhe calcular e ainda não escreveu nada
 * tem o mesmo valor de quem ficou com o padrão.
 */
export function TaskPriorityField({
  label,
  value,
  issue,
  onChange,
}: Readonly<TaskPriorityFieldProps>) {
  const selectId = useId();
  const helpId = useId();
  const level = writtenLevel(value);
  const [calculating, setCalculating] = useState(level === undefined);
  const calculated = calculating || level === undefined;

  function choose(chosen: string) {
    const calculates = chosen === EXPRESSION;
    setCalculating(calculates);
    if (!calculates) {
      onChange(chosen);
    }
  }

  function writeExpression(written: string) {
    setCalculating(true);
    onChange(written.trim() === '' ? undefined : written);
  }

  return (
    <div className="mb-3">
      <CFormSelect
        id={selectId}
        label={label}
        text={PRIORITY_HELP}
        aria-describedby={helpId}
        value={calculated ? EXPRESSION : level}
        onChange={(event) => choose(event.target.value)}
      >
        <PriorityOptions />
        <option value={EXPRESSION}>Calcular por expressão</option>
      </CFormSelect>
      {calculated ? (
        <ExpressionInput
          name="Expressão da prioridade"
          label="Expressão da prioridade"
          value={value ?? ''}
          placeholder="Por exemplo: etapas.pedido.valor > 10000 ? 1 : 5"
          issue={issue}
          onChange={writeExpression}
        />
      ) : null}
    </div>
  );
}
