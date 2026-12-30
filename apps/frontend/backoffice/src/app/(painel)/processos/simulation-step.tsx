import { CButton, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { SimulationAnswer } from '@/shared/api/process-simulation-contract';
import { collectionItemText } from '@/shared/process/collection-item';
import type { FieldValues, StepField } from '@/shared/process/fields';
import { FormRuleStatus } from '@/shared/process/form-rule-status';
import { StepInstanceLine } from '@/shared/process/step-instance-line';
import { type FormRules, useFormRules } from '@/shared/process/use-form-rules';
import type { FieldChange } from '@/shared/process/use-task-decision';
import { EMPTY_DECLARATIONS } from './model/declarations';
import { groupsProblem, noteOf, withoutHidden } from './simulation-answers';
import { SimulationCandidates } from './simulation-candidates';
import type { AwaitedMessage } from './simulation-delivery';
import { FieldInput } from './simulation-field-input';
import { FlowTimeNote } from './simulation-flow-time';
import { StepAnswers, type StepAnswersProps } from './simulation-step-answers';

export interface SimulationStepProps
  extends Pick<StepAnswersProps, 'open' | 'busy' | 'onAct' | 'expiresByExit'>,
    Partial<
      Pick<
        StepAnswersProps,
        'declarations' | 'listened' | 'awaited' | 'delivery'
      >
    > {}

const NOTHING_LISTENED: readonly (string | null)[] = [];
const NOTHING_AWAITED: readonly AwaitedMessage[] = [];

/** As respostas que levam a carga do próprio evento, e não os campos da etapa. */
const EVENT_ANSWERS: ReadonlySet<SimulationAnswer['type']> = new Set([
  'activity-failed',
  'child-escalated',
  'signal-received',
  'message-received',
]);

interface StepFieldsProps {
  readonly fields: readonly StepField[];
  /** Os campos que aparecem com o que está preenchido. */
  readonly visible: readonly StepField[];
  readonly values: FieldValues;
  readonly checked: boolean;
  readonly rules: FormRules<StepField>;
  readonly onChange: (change: FieldChange) => void;
}

function StepFields({
  fields,
  visible,
  values,
  checked,
  rules,
  onChange,
}: Readonly<StepFieldsProps>) {
  const id = useId();
  return (
    <>
      {visible.map((field) => (
        <FieldInput
          key={field.id}
          field={field}
          id={`${id}-${field.id}`}
          value={values[field.id]}
          checked={checked}
          onChange={(value) => onChange({ fieldId: field.id, value })}
        />
      ))}
      <FormRuleStatus
        status={rules.status}
        fields={fields}
        visible={visible}
        onRetry={rules.retry}
      />
    </>
  );
}

/** A etapa parada num erro sem captura: uma pessoa confirma o fim do caminho. */
function FailedStep({ open, busy, onAct }: Readonly<SimulationStepProps>) {
  const id = useId();
  const [note, setNote] = useState('');
  useFormGuard({ value: note, pristine: '' });
  return (
    <li>
      <section
        aria-labelledby={`${id}-title`}
        className="border border-danger rounded p-2 d-grid gap-2"
      >
        <h4 id={`${id}-title`} className="h6 mb-0">
          {open.name}
        </h4>
        <p className="small mb-0">
          O erro não foi capturado. Confirme para encerrar o caminho aqui.
        </p>
        <CFormInput
          id={`${id}-note`}
          size="sm"
          label="Observação"
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
        <CButton
          size="sm"
          color="danger"
          type="button"
          disabled={busy}
          onClick={() =>
            onAct({
              type: 'complete',
              step: open.step,
              token: open.token,
              note: noteOf(note),
            })
          }
        >
          Confirmar erro
        </CButton>
      </section>
    </li>
  );
}

/** Uma etapa aberta da simulação: os campos dela e as ações que o serviço aceita ali. */
export function SimulationStep({
  open,
  busy,
  onAct,
  expiresByExit,
  declarations = EMPTY_DECLARATIONS,
  listened = NOTHING_LISTENED,
  awaited = NOTHING_AWAITED,
  delivery,
}: Readonly<SimulationStepProps>) {
  const id = useId();
  const [values, setValues] = useState<FieldValues>(open.initialValues);
  const [note, setNote] = useState('');
  const [checked, setChecked] = useState(false);
  useFormGuard({ value: [values, note] });
  const rules = useFormRules(open.fields);
  const fields = rules.visible(values);
  const problem = groupsProblem({ fields, values });
  const titleId = `${id}-title`;
  const itemId = `${id}-item`;
  const oneOfMany = open.item ?? open.repetition;
  const labelledBy = oneOfMany === undefined ? titleId : `${titleId} ${itemId}`;

  if (open.state === 'waiting') {
    return (
      <li className="small">
        <strong>{open.name}</strong>
        <span className="d-block text-body-secondary">
          Esperando os outros caminhos chegarem.
        </span>
      </li>
    );
  }

  if (open.state === 'failed') {
    return <FailedStep open={open} busy={busy} onAct={onAct} />;
  }

  function act(answer: SimulationAnswer) {
    const refused =
      !EVENT_ANSWERS.has(answer.type) &&
      'values' in answer &&
      problem !== undefined;
    setChecked(refused);
    if (!refused) {
      onAct(answer);
    }
  }

  return (
    <li>
      <section
        aria-labelledby={labelledBy}
        className="border rounded p-2 d-grid gap-2"
      >
        <h4 id={titleId} className="h6 mb-0">
          {open.name}
        </h4>
        {open.item === undefined ? null : (
          <p id={itemId} className="small text-body-secondary mb-0">
            {collectionItemText(open.item)}
          </p>
        )}
        <StepInstanceLine id={itemId} instance={open.repetition} />
        <FlowTimeNote open={open} />
        {open.state === 'scope' ? (
          <p className="small text-body-secondary mb-0">
            As etapas de dentro seguem na lista. Aqui você dispara os eventos de
            borda do subprocesso.
          </p>
        ) : null}
        {open.candidates === undefined ? null : (
          <SimulationCandidates candidates={open.candidates} />
        )}
        <StepFields
          fields={open.fields}
          visible={fields}
          values={values}
          checked={checked}
          rules={rules}
          onChange={({ fieldId, value }) =>
            setValues((current) => ({ ...current, [fieldId]: value }))
          }
        />
        <CFormInput
          id={`${id}-note`}
          size="sm"
          label="Observação"
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
        {checked && problem !== undefined ? (
          <p role="alert" className="small text-danger mb-0">
            {problem}
          </p>
        ) : null}
        <StepAnswers
          open={open}
          busy={busy}
          onAct={act}
          expiresByExit={expiresByExit}
          declarations={declarations}
          listened={listened}
          awaited={awaited}
          delivery={delivery}
          values={withoutHidden({
            values,
            fields: open.fields,
            visible: fields,
          })}
          blocked={rules.status !== 'ready'}
          note={note}
        />
      </section>
    </li>
  );
}
