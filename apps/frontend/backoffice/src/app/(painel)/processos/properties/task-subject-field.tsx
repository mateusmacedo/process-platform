import { CFormSelect, CFormTextarea } from '@coreui/react';
import { useId, useState } from 'react';

import type { ProcessIssue } from '../model/issues';
import {
  fromTextLiteral,
  toTextLiteral,
} from '../model/task-brief-expressions';
import { ExpressionInput } from './expression-input';

const TEXT = 'text';
const EXPRESSION = 'expression';

/** Até onde o assunto calculado vale; acima disso, a tarefa fica com o nome da etapa. */
const MAX_SUBJECT = 200;

const SUBJECT_HELP =
  'É o título da tarefa para quem a recebe. Sem assunto, vale o nome da etapa.';

/** O texto comum que está gravado; `undefined` quando o assunto é calculado. */
function writtenText(value: string | undefined): string | undefined {
  return value === undefined ? '' : fromTextLiteral(value);
}

function filledOrNothing(value: string): string | undefined {
  return value.trim() === '' ? undefined : value;
}

export interface TaskSubjectFieldProps {
  readonly label: string;
  /** A expressão gravada no bloco; sem ela, a tarefa fica com o nome da etapa. */
  readonly value: string | undefined;
  /** O problema que a validação apontou na expressão. */
  readonly issue?: ProcessIssue;
  readonly onChange: (value: string | undefined) => void;
}

/**
 * O assunto da tarefa: um texto comum, que a tela grava como expressão, ou uma expressão que o calcula com os dados das
 * etapas anteriores.
 *
 * WHY: a forma fica na tela, porque o documento só tem a expressão: quem escolhe calcular e ainda não escreveu nada
 * tem o mesmo valor de quem não deu assunto.
 */
export function TaskSubjectField({
  label,
  value,
  issue,
  onChange,
}: Readonly<TaskSubjectFieldProps>) {
  const formId = useId();
  const helpId = useId();
  const textId = useId();
  const text = writtenText(value);
  const [calculating, setCalculating] = useState(text === undefined);
  const calculated = calculating || text === undefined;

  function chooseForm(form: string) {
    setCalculating(form === EXPRESSION);
    if (form === TEXT && text === undefined) {
      onChange(undefined);
    }
  }

  function writeText(written: string) {
    const filled = filledOrNothing(written);
    onChange(filled === undefined ? undefined : toTextLiteral(filled));
  }

  function writeExpression(written: string) {
    setCalculating(true);
    onChange(filledOrNothing(written));
  }

  return (
    <div className="mb-3">
      <CFormSelect
        id={formId}
        label={label}
        text={SUBJECT_HELP}
        aria-describedby={helpId}
        value={calculated ? EXPRESSION : TEXT}
        onChange={(event) => chooseForm(event.target.value)}
      >
        <option value={TEXT}>Texto</option>
        <option value={EXPRESSION}>Calcular por expressão</option>
      </CFormSelect>
      {calculated ? (
        <ExpressionInput
          name="Expressão do assunto"
          label="Expressão do assunto"
          value={value ?? ''}
          placeholder="Por exemplo: 'Compra de ' + etapas.pedido.item"
          issue={issue}
          onChange={writeExpression}
        />
      ) : (
        <CFormTextarea
          id={textId}
          label="Texto do assunto"
          className="mt-1"
          rows={2}
          maxLength={MAX_SUBJECT}
          value={text}
          onChange={(event) => writeText(event.target.value)}
        />
      )}
    </div>
  );
}
