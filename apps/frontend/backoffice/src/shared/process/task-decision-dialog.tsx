'use client';

import { CFormSelect, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import type {
  DecisionReceipt,
  TaskData,
  TaskException,
  TaskField,
} from '@/shared/api/task-contract';
import { CheckField } from '@/shared/ui/check-field';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

import { CheckedFieldInput } from './checked-field-input';
import { collectionItemText } from './collection-item';
import type { FieldInputValue } from './fields';
import { FormRuleStatus } from './form-rule-status';
import { TaskFieldInput } from './task-field-input';
import { taskKindText } from './task-kind-text';
import {
  type DecisionMode,
  type TaskDecisionForm,
  useTaskDecision,
} from './use-task-decision';

const NONE = '';
const RESOLVE: DecisionMode = 'resolve';
const RAISE: DecisionMode = 'raise';

interface DecisionPartProps {
  readonly task: TaskData;
  readonly form: TaskDecisionForm;
}

/** O título da janela: a tarefa de compensação já se chama "Desfazer: <etapa>", e as outras são "Decidir: <etapa>". */
function titleOf(task: TaskData): string {
  return task.nodeKind === 'compensation'
    ? task.stepName
    : `Decidir: ${task.stepName}`;
}

function resolveText(task: TaskData): string {
  return task.resolution === 'complete'
    ? 'Concluir a etapa'
    : 'Escolher o caminho';
}

function confirmLabelOf({ task, form }: DecisionPartProps): string {
  if (form.checking) {
    return 'Conferindo na API…';
  }
  if (form.mode === 'raise') {
    return 'Acionar exceção';
  }
  if (task.nodeKind === 'compensation') {
    return 'Concluir compensação';
  }
  return task.resolution === 'complete'
    ? 'Concluir etapa'
    : 'Seguir pelo caminho';
}

function ModeChoice({ task, form }: Readonly<DecisionPartProps>) {
  const id = useId();
  return (
    <CFormSelect
      id={id}
      size="sm"
      label="O que fazer"
      value={form.mode}
      onChange={(event) =>
        form.setMode(event.target.value === RAISE ? RAISE : RESOLVE)
      }
    >
      <option value={RESOLVE}>{resolveText(task)}</option>
      <option value={RAISE}>Acionar uma exceção</option>
    </CFormSelect>
  );
}

function ExitChoice({ task, form }: Readonly<DecisionPartProps>) {
  const id = useId();
  if (task.resolution !== 'choose') {
    return null;
  }
  if (task.nodeKind === 'inclusive-split') {
    return (
      <fieldset>
        <legend className="small mb-1">
          Caminhos por onde o processo segue
        </legend>
        {task.choices.map((choice) => (
          <CheckField
            key={choice.id}
            id={`${id}-${choice.id}`}
            label={choice.name}
            checked={form.exits.includes(choice.id)}
            onChange={(chosen) => form.setExit({ exitId: choice.id, chosen })}
          />
        ))}
      </fieldset>
    );
  }
  return (
    <CFormSelect
      id={id}
      size="sm"
      label="Caminho"
      value={form.exits.at(0) ?? NONE}
      onChange={(event) =>
        form.setExit({
          exitId: event.target.value,
          chosen: event.target.value !== NONE,
        })
      }
    >
      <option value={NONE}>Selecione</option>
      {task.choices.map((choice) => (
        <option key={choice.id} value={choice.id}>
          {choice.name}
        </option>
      ))}
    </CFormSelect>
  );
}

function exceptionEffect(exception: TaskException): string {
  return exception.interrupting
    ? 'interrompe a etapa'
    : 'abre um caminho a mais, e a etapa continua';
}

function ExceptionChoice({ task, form }: Readonly<DecisionPartProps>) {
  const id = useId();
  return (
    <CFormSelect
      id={id}
      size="sm"
      label="Exceção"
      value={form.exception}
      onChange={(event) => form.setException(event.target.value)}
    >
      <option value={NONE}>Selecione</option>
      {task.exceptions.map((exception) => (
        <option key={exception.id} value={exception.id}>
          {exception.name} ({exceptionEffect(exception)})
        </option>
      ))}
    </CFormSelect>
  );
}

interface FieldPartProps {
  readonly field: TaskField;
  readonly form: TaskDecisionForm;
}

/** Um campo da etapa; o conferido por API confere ao sair e leva o foco na recusa. */
function DecisionField({ field, form }: Readonly<FieldPartProps>) {
  const value = Object.hasOwn(form.values, field.id)
    ? form.values[field.id]
    : undefined;
  const change = (next: FieldInputValue) =>
    form.setValue({ fieldId: field.id, value: next });
  const { checks, values } = form;
  if (field.check) {
    return (
      <CheckedFieldInput
        field={field}
        value={value}
        state={checks.stateOf(field, values)}
        focusSignal={
          checks.focus?.fieldId === field.id ? checks.focus.signal : 0
        }
        onChange={change}
        onLeave={() => checks.verify({ field, values })}
        onRetry={() => checks.verify({ field, values, again: true })}
      />
    );
  }
  return (
    <TaskFieldInput
      field={field}
      checked={form.checked}
      value={value}
      onChange={change}
      sendFile={form.sendFile}
      onPendingChange={(pending) =>
        form.setPending({ fieldId: field.id, pending })
      }
    />
  );
}

function ResolveFields({ task, form }: Readonly<DecisionPartProps>) {
  return (
    <>
      {form.fields.map((field) => (
        <DecisionField key={field.id} field={field} form={form} />
      ))}
      {form.sending ? (
        <p className="small text-body-secondary mb-0">
          Aguarde o envio do arquivo terminar para concluir.
        </p>
      ) : null}
      <FormRuleStatus
        status={form.rules.status}
        fields={task.fields}
        visible={form.fields}
        onRetry={form.rules.retry}
      />
      <ExitChoice task={task} form={form} />
    </>
  );
}

export interface TaskDecisionDialogProps {
  /** A tarefa a decidir; `null` com a janela fechada. */
  readonly task: TaskData | null;
  readonly workspaceId: string;
  readonly onClose: () => void;
  /** A decisão foi gravada e segue para o processo. */
  readonly onDecided: (receipt: DecisionReceipt) => void;
}

interface DecisionModalProps extends Omit<TaskDecisionDialogProps, 'task'> {
  readonly task: TaskData;
}

function DecisionModal({
  task,
  workspaceId,
  onClose,
  onDecided,
}: Readonly<DecisionModalProps>) {
  const noteId = useId();
  const form = useTaskDecision({ task, workspaceId });

  async function confirm() {
    const receipt = await form.submit();
    if (receipt) {
      onDecided(receipt);
    }
  }

  return (
    <ConfirmModal
      visible
      title={titleOf(task)}
      confirmLabel={confirmLabelOf({ task, form })}
      busy={form.busy}
      confirmDisabled={
        form.mode === 'resolve' &&
        (form.sending || form.rules.status !== 'ready')
      }
      onConfirm={confirm}
      onCancel={onClose}
    >
      <div className="d-grid gap-2">
        <p className="small text-body-secondary mb-0">
          {taskKindText(task.nodeKind)}, na versão {task.processVersion} do
          processo.
        </p>
        {task.description === undefined ? null : (
          <p className="small mb-0">{task.description}</p>
        )}
        {task.item === undefined ? null : (
          <p className="small fw-semibold mb-0">
            {collectionItemText(task.item)}
          </p>
        )}
        {task.rejection ? (
          <p role="alert" className="small text-danger mb-0">
            O processo recusou a decisão anterior: {task.rejection}
          </p>
        ) : null}
        {task.exceptions.length > 0 ? (
          <ModeChoice task={task} form={form} />
        ) : null}
        {form.mode === 'raise' ? (
          <ExceptionChoice task={task} form={form} />
        ) : (
          <ResolveFields task={task} form={form} />
        )}
        <CFormTextarea
          id={noteId}
          label="Observação"
          rows={2}
          value={form.note}
          onChange={(event) => form.setNote(event.target.value)}
        />
        {form.problem ? (
          <p role="alert" className="small text-danger mb-0">
            {form.problem}
          </p>
        ) : null}
      </div>
    </ConfirmModal>
  );
}

/**
 * A decisão de uma tarefa pela rota do serviço `task`: concluir a etapa, escolher o caminho (um, ou vários na decisão
 * inclusiva) ou acionar uma exceção, com os campos da etapa e a observação.
 */
export function TaskDecisionDialog(props: Readonly<TaskDecisionDialogProps>) {
  const { task } = props;
  if (task === null) {
    return null;
  }
  return <DecisionModal key={task.taskId} {...props} task={task} />;
}
