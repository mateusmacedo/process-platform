import { CButton } from '@coreui/react';

import { kindOf } from '../model/block-specs';
import { completionExamples, keyToPin } from '../model/completion-condition';
import type { OfferedStep } from '../model/data-catalog';
import type { ProcessIssue } from '../model/issues';
import {
  type RepetitionEdit,
  type StepRepetition,
  withCompletionCondition,
} from '../model/repetition';
import type { ProcessNode } from '../process-graph';
import { ExpressionInput } from './expression-input';

const LABEL = 'Condição de conclusão';

const HELP =
  'Conferida a cada resposta: quando for verdadeira, as instâncias que faltam são dispensadas, e a etapa segue. Sem condição, a etapa espera todas.';

export interface CompletionConditionFieldProps {
  readonly node: ProcessNode;
  readonly repetition: StepRepetition;
  /** O que a própria etapa oferece, com a chave pela qual a condição lê as respostas dela. */
  readonly own: OfferedStep;
  readonly issue: ProcessIssue | undefined;
  readonly onEdit: (edit: RepetitionEdit) => void;
}

/** A expressão que encerra a etapa antes de todas responderem, com condições prontas para começar. */
export function CompletionConditionField({
  node,
  repetition,
  own,
  issue,
  onEdit,
}: Readonly<CompletionConditionFieldProps>) {
  const stepKey = own.key;
  const examples = completionExamples({ kind: kindOf(node), stepKey });

  function write(condition: string, typing: string | null) {
    onEdit({
      repetition: withCompletionCondition(repetition, condition),
      key: keyToPin({ node, stepKey, condition }),
      typing,
    });
  }

  return (
    <div className="mb-3">
      <ExpressionInput
        name={LABEL}
        label={LABEL}
        value={repetition.completionCondition ?? ''}
        issue={issue}
        onChange={(text) => write(text, 'repetition-condition')}
      />
      <p className="form-text mb-1">{HELP}</p>
      <ul className="list-unstyled d-grid gap-1 mb-0">
        {examples.map(({ label, expression }) => (
          <li
            key={label}
            className="d-flex align-items-center justify-content-between gap-2"
          >
            <span className="small text-break">
              <code>{expression}</code>
              <span className="text-body-secondary">: {label}</span>
            </span>
            <CButton
              type="button"
              color="secondary"
              variant="ghost"
              size="sm"
              aria-label={`Usar a condição "${label}"`}
              onClick={() => write(expression, null)}
            >
              Usar
            </CButton>
          </li>
        ))}
      </ul>
    </div>
  );
}
