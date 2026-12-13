import { useState } from 'react';

import type { TaskAssignee, TaskData } from '@/shared/api/task-contract';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

import { AssigneeFields, chosenAssignee } from './assignee-fields';

export interface ReassignDialogProps {
  /** A tarefa a reatribuir; `null` com a janela fechada. */
  readonly task: TaskData | null;
  readonly busy: boolean;
  /** Por que a última reatribuição não seguiu; vazio sem problema. */
  readonly problem: string;
  readonly onConfirm: (assignee: TaskAssignee) => Promise<void>;
  readonly onCancel: () => void;
}

interface ReassignFormProps extends Omit<ReassignDialogProps, 'task'> {
  readonly task: TaskData;
}

/** O formulário da janela, que começa pelo responsável atual da tarefa. */
function ReassignForm({
  task,
  busy,
  problem,
  onConfirm,
  onCancel,
}: Readonly<ReassignFormProps>) {
  const [draft, setDraft] = useState<TaskAssignee>(task.assignee);
  const chosen = chosenAssignee(draft);
  return (
    <ConfirmModal
      visible
      title={`Reatribuir: ${task.stepName}`}
      confirmLabel="Reatribuir"
      busy={busy}
      confirmDisabled={chosen === null}
      onConfirm={() => (chosen === null ? undefined : onConfirm(chosen))}
      onCancel={onCancel}
    >
      <p className="small text-body-secondary">
        Quem assumiu a tarefa a solta, e ela passa a quem responde pelo destino.
      </p>
      <AssigneeFields draft={draft} onChange={setDraft} />
      {problem ? (
        <p role="alert" className="small text-danger mb-0">
          {problem}
        </p>
      ) : null}
    </ConfirmModal>
  );
}

/** A janela de reatribuir a tarefa a qualquer membro, a um papel ou a uma pessoa do workspace ativo. */
export function ReassignDialog(props: Readonly<ReassignDialogProps>) {
  const { task } = props;
  if (task === null) {
    return null;
  }
  return <ReassignForm key={task.taskId} {...props} task={task} />;
}
