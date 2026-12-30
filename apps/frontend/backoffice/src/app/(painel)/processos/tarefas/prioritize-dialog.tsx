import { CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { TaskData } from '@/shared/api/task-contract';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { PriorityOptions } from './priority-options';

export interface PrioritizeDialogProps {
  /** A tarefa a priorizar; `null` com a janela fechada. */
  readonly task: TaskData | null;
  readonly busy: boolean;
  /** Por que a última alteração não seguiu; vazio sem problema. */
  readonly problem: string;
  readonly onConfirm: (priority: number) => Promise<void>;
  readonly onCancel: () => void;
}

interface PrioritizeFormProps extends Omit<PrioritizeDialogProps, 'task'> {
  readonly task: TaskData;
}

/** O formulário da janela, que começa pela prioridade atual da tarefa. */
function PrioritizeForm({
  task,
  busy,
  problem,
  onConfirm,
  onCancel,
}: Readonly<PrioritizeFormProps>) {
  const selectId = useId();
  const helpId = useId();
  const [priority, setPriority] = useState(task.priority);
  useFormGuard({ value: priority });
  return (
    <ConfirmModal
      visible
      title={`Alterar prioridade: ${task.subject}`}
      confirmLabel="Alterar prioridade"
      busy={busy}
      confirmDisabled={priority === task.priority}
      onConfirm={() => onConfirm(priority)}
      onCancel={onCancel}
    >
      <CFormSelect
        id={selectId}
        label="Prioridade"
        className="mb-2"
        value={priority}
        text="A prioridade ajuda a escolher o que fazer antes; a ordem da lista não muda."
        aria-describedby={helpId}
        onChange={(event) => setPriority(Number(event.target.value))}
      >
        <PriorityOptions />
      </CFormSelect>
      {problem ? (
        <p role="alert" className="small text-danger mb-0">
          {problem}
        </p>
      ) : null}
    </ConfirmModal>
  );
}

/** A janela de alterar a prioridade da tarefa, para quem distribui as tarefas do workspace. */
export function PrioritizeDialog(props: Readonly<PrioritizeDialogProps>) {
  const { task } = props;
  if (task === null) {
    return null;
  }
  return <PrioritizeForm key={task.taskId} {...props} task={task} />;
}
