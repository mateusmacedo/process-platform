import { CButton, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';
import type {
  OpenStep,
  SimulationAnswer,
} from '@/shared/api/process-simulation-contract';
import { collectionItemText } from '@/shared/process/collection-item';
import type { FieldValues, StepField } from '@/shared/process/fields';
import { FormRuleStatus } from '@/shared/process/form-rule-status';
import { type FormRules, useFormRules } from '@/shared/process/use-form-rules';
import type { FieldChange } from '@/shared/process/use-task-decision';
import { CheckField } from '@/shared/ui/check-field';
import { type Declarations, EMPTY_DECLARATIONS } from './model/declarations';
import {
  filledValues,
  groupsProblem,
  noteOf,
  withoutHidden,
} from './simulation-answers';
import {
  ActivityFailure,
  ChildEscalation,
  SignalArrival,
} from './simulation-event-answers';
import { FieldInput } from './simulation-field-input';

export interface SimulationStepProps {
  readonly open: OpenStep;
  /** Há um pedido a caminho; as ações esperam. */
  readonly busy: boolean;
  readonly onAct: (answer: SimulationAnswer) => void;
  /**
   * O prazo de atendimento da etapa de uma pessoa vence pela saída "Prazo expirado"; é falso quando o desenho manda
   * abrir uma intervenção ou reatribuir, que a simulação não faz e recusa. Sem ele, vale verdadeiro.
   */
  readonly expiresByExit?: boolean;
  /** As declarações do processo, de onde vêm os códigos, os nomes e as cargas do que chega de fora. */
  readonly declarations?: Declarations;
  /** Os sinais que a etapa escuta agora; `null` é a escuta de qualquer sinal. */
  readonly listened?: readonly (string | null)[];
}

const NOTHING_LISTENED: readonly (string | null)[] = [];

/** As respostas que levam a carga do próprio evento, e não os campos da etapa. */
const EVENT_ANSWERS: readonly SimulationAnswer['type'][] = [
  'activity-failed',
  'child-escalated',
  'signal-received',
];

interface StepActionsProps extends SimulationStepProps {
  readonly values: FieldValues;
  /** As regras de exibição ainda não foram calculadas: as ações que levam valores esperam. */
  readonly blocked: boolean;
  readonly note: string;
}

/** O que a etapa espera de uma pessoa: concluir ou escolher por onde seguir. */
function PersonActions({
  open,
  busy,
  blocked,
  onAct,
  values,
  note,
}: Readonly<StepActionsProps>) {
  const base = { step: open.step, token: open.token };
  if (open.resolution === 'complete') {
    return (
      <CButton
        size="sm"
        color="primary"
        type="button"
        disabled={busy || blocked}
        onClick={() =>
          onAct({
            type: 'complete',
            ...base,
            values: filledValues(values),
            note: noteOf(note),
          })
        }
      >
        Concluir
      </CButton>
    );
  }
  if (open.resolution === 'choose' && !open.multiple) {
    return open.choices.map((choice) => (
      <CButton
        key={choice.id}
        size="sm"
        color="primary"
        variant="outline"
        type="button"
        disabled={busy || blocked}
        onClick={() =>
          onAct({
            type: 'choose',
            ...base,
            exits: [choice.id],
            values: filledValues(values),
            note: noteOf(note),
          })
        }
      >
        {`Seguir: ${choice.name}`}
      </CButton>
    ));
  }
  return null;
}

/**
 * O tempo vence a etapa: o temporizador, a espera com prazo e a etapa de uma pessoa com prazo de atendimento (a tarefa
 * humana e a aprovação, que seguem pela saída "Prazo expirado", a não ser que o desenho abra intervenção ou reatribua).
 */
function deadlineApplies(props: Readonly<SimulationStepProps>): boolean {
  const { open, expiresByExit = true } = props;
  if (open.waiting === 'time') {
    return true;
  }
  if (open.waiting === 'message') {
    return open.times.deadline !== null;
  }
  return (
    open.waiting === 'person' && open.times.dueIn !== null && expiresByExit
  );
}

/** "Prazo vencido": a simulação segue como se o tempo da etapa tivesse acabado. */
function DeadlineAction(props: Readonly<SimulationStepProps>) {
  const { open, busy, onAct } = props;
  if (!deadlineApplies(props)) {
    return null;
  }
  return (
    <CButton
      size="sm"
      color="primary"
      variant="outline"
      type="button"
      disabled={busy}
      onClick={() =>
        onAct({ type: 'deadline', step: open.step, token: open.token })
      }
    >
      Prazo vencido
    </CButton>
  );
}

/** O que a etapa espera de fora: o resultado de uma atividade ou uma mensagem. */
function SignalActions({
  open,
  busy,
  blocked,
  onAct,
  values,
}: Readonly<StepActionsProps>) {
  const base = { step: open.step, token: open.token };
  return (
    <>
      {open.waiting === 'activity' ? (
        <CButton
          size="sm"
          color="primary"
          type="button"
          disabled={busy || blocked}
          onClick={() =>
            onAct({
              type: 'activity-result',
              ...base,
              values: filledValues(values),
            })
          }
        >
          Informar o resultado
        </CButton>
      ) : null}
      {open.waiting === 'message' ? (
        <CButton
          size="sm"
          color="primary"
          type="button"
          disabled={busy}
          onClick={() => onAct({ type: 'message', ...base })}
        >
          Mensagem recebida
        </CButton>
      ) : null}
    </>
  );
}

function StepActions(props: Readonly<StepActionsProps>) {
  const { open, busy, onAct, note } = props;
  return (
    <div className="d-flex flex-wrap gap-2">
      {open.waiting === 'person' ? <PersonActions {...props} /> : null}
      {open.waiting === 'person' ? null : <SignalActions {...props} />}
      <DeadlineAction
        open={open}
        busy={busy}
        onAct={onAct}
        expiresByExit={props.expiresByExit}
      />
      {open.exceptions.map((exception) => (
        <CButton
          key={exception.id}
          size="sm"
          color="danger"
          variant="outline"
          type="button"
          disabled={busy}
          onClick={() =>
            onAct({
              type: 'raise',
              step: open.step,
              token: open.token,
              exception: exception.id,
              note: noteOf(note),
            })
          }
        >
          {`Exceção: ${exception.name}`}
        </CButton>
      ))}
    </div>
  );
}

/** A escolha de mais de um caminho: marca as saídas e segue por elas de uma vez. */
function ManyChoices({
  open,
  busy,
  blocked,
  onAct,
  values,
  note,
}: Readonly<StepActionsProps>) {
  const id = useId();
  const [marked, setMarked] = useState<readonly string[]>([]);

  function toggleMark(exitId: string) {
    setMarked((current) =>
      current.includes(exitId)
        ? current.filter((candidate) => candidate !== exitId)
        : [...current, exitId],
    );
  }

  return (
    <fieldset>
      <legend className="small mb-1">Caminhos que seguem</legend>
      {open.choices.map((choice) => (
        <CheckField
          key={choice.id}
          id={`${id}-exit-${choice.id}`}
          label={choice.name}
          checked={marked.includes(choice.id)}
          onChange={() => toggleMark(choice.id)}
        />
      ))}
      <CButton
        size="sm"
        color="primary"
        type="button"
        className="mt-1"
        disabled={busy || blocked || marked.length === 0}
        onClick={() =>
          onAct({
            type: 'choose',
            step: open.step,
            token: open.token,
            exits: marked,
            values: filledValues(values),
            note: noteOf(note),
          })
        }
      >
        Seguir pelos marcados
      </CButton>
    </fieldset>
  );
}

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
}: Readonly<SimulationStepProps>) {
  const id = useId();
  const [values, setValues] = useState<FieldValues>(open.initialValues);
  const [note, setNote] = useState('');
  const [checked, setChecked] = useState(false);
  const rules = useFormRules(open.fields);
  const fields = rules.visible(values);
  const problem = groupsProblem({ fields, values });
  const titleId = `${id}-title`;
  const itemId = `${id}-item`;
  const labelledBy = open.item === undefined ? titleId : `${titleId} ${itemId}`;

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
      !EVENT_ANSWERS.includes(answer.type) &&
      'values' in answer &&
      problem !== undefined;
    setChecked(refused);
    if (!refused) {
      onAct(answer);
    }
  }

  const actions = {
    open,
    busy,
    onAct: act,
    expiresByExit,
    values: withoutHidden({ values, fields: open.fields, visible: fields }),
    blocked: rules.status !== 'ready',
    note,
  };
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
        <StepActions {...actions} />
        {open.waiting === 'activity' ? (
          <ActivityFailure
            open={open}
            busy={busy}
            declarations={declarations}
            onAct={act}
          />
        ) : null}
        {open.kind === 'subprocess' && open.state === 'pending' ? (
          <ChildEscalation
            open={open}
            busy={busy}
            declarations={declarations}
            onAct={act}
          />
        ) : null}
        {listened.length > 0 ? (
          <SignalArrival
            open={open}
            busy={busy}
            declarations={declarations}
            listened={listened}
            onAct={act}
          />
        ) : null}
        {open.waiting === 'person' &&
        open.resolution === 'choose' &&
        open.multiple ? (
          <ManyChoices {...actions} />
        ) : null}
      </section>
    </li>
  );
}
