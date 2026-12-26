import { CFormInput, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { RepetitionMode } from '@/shared/process/step-instance';

import {
  isConcurrency,
  MAX_CONCURRENCY,
  MIN_CONCURRENCY,
} from '../model/fields';
import type { ProcessIssue } from '../model/issues';
import {
  isRepetitionMode,
  type RepetitionEdit,
  type StepRepetition,
  withConcurrency,
  withMode,
} from '../model/repetition';
import { blockIssue } from './block-issue';
import type { ChoiceOption } from './field-controls';
import { concurrencyOf } from './for-each-fields';

const MODES: readonly ChoiceOption<RepetitionMode>[] = [
  { value: 'parallel', label: 'Ao mesmo tempo' },
  { value: 'sequential', label: 'Uma de cada vez' },
];

const MODE_HELP: Readonly<Record<RepetitionMode, string>> = {
  parallel: 'As instâncias abrem juntas, e cada pessoa responde a sua.',
  sequential: 'A instância seguinte abre quando a anterior termina.',
};

const CONCURRENCY_HELP =
  'Quando uma instância termina, a seguinte abre. Sem número, todas abrem de uma vez.';
const CONCURRENCY_PROBLEM = `O número de instâncias ao mesmo tempo precisa ser um número inteiro de ${MIN_CONCURRENCY} a ${MAX_CONCURRENCY}.`;

export interface RepetitionModeFieldsProps {
  readonly nodeId: string;
  readonly repetition: StepRepetition;
  readonly issues: readonly ProcessIssue[];
  readonly onEdit: (edit: RepetitionEdit) => void;
}

/** O teto de instâncias abertas; o valor fora da faixa fica no rascunho como foi digitado, com o aviso no campo. */
function ConcurrencyField({
  nodeId,
  repetition,
  issues,
  onEdit,
}: Readonly<RepetitionModeFieldsProps>) {
  const id = useId();
  const { maxConcurrency } = repetition;
  const valid = maxConcurrency === undefined || isConcurrency(maxConcurrency);
  const code = 'invalid-repetition-concurrency';
  const found = blockIssue({ issues, code, nodeId });
  const problem = valid ? found?.message : CONCURRENCY_PROBLEM;
  return (
    <CFormInput
      id={id}
      type="number"
      label="Quantas ao mesmo tempo"
      className="mb-3"
      min={MIN_CONCURRENCY}
      max={MAX_CONCURRENCY}
      step={1}
      text={CONCURRENCY_HELP}
      invalid={problem !== undefined}
      feedbackInvalid={problem}
      value={maxConcurrency === undefined ? '' : String(maxConcurrency)}
      onChange={(event) =>
        onEdit({
          repetition: withConcurrency(
            repetition,
            concurrencyOf(event.target.value),
          ),
          typing: 'repetition-concurrency',
        })
      }
    />
  );
}

/** Se as instâncias abrem juntas ou uma depois da outra e, juntas, quantas de cada vez. */
export function RepetitionModeFields(
  props: Readonly<RepetitionModeFieldsProps>,
) {
  const { repetition, onEdit } = props;
  const id = useId();
  return (
    <>
      <CFormSelect
        id={id}
        className="mb-3"
        label="Como as instâncias abrem"
        text={MODE_HELP[repetition.mode]}
        value={repetition.mode}
        onChange={(event) => {
          const chosen = event.target.value;
          if (isRepetitionMode(chosen)) {
            onEdit({ repetition: withMode(repetition, chosen), typing: null });
          }
        }}
      >
        {MODES.map(({ value, label }) => (
          <option key={value} value={value}>
            {label}
          </option>
        ))}
      </CFormSelect>
      {repetition.mode === 'parallel' ? <ConcurrencyField {...props} /> : null}
    </>
  );
}
