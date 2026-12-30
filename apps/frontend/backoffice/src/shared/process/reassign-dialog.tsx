import { useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { TaskCandidate } from '@/shared/api/task-candidates-contract';
import type { TaskData } from '@/shared/api/task-contract';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import {
  type CandidatesDraft,
  chosenCandidates,
  draftOf,
} from './task-candidates-draft';
import { CandidatesFields } from './task-candidates-fields';
import { candidatesText } from './task-candidates-text';
import { useTaskViewer } from './use-task-viewer';

export interface ReassignDialogProps {
  /** A tarefa a reatribuir; `null` com a janela fechada. */
  readonly task: TaskData | null;
  readonly busy: boolean;
  /** Por que a última reatribuição não seguiu; vazio sem problema. */
  readonly problem: string;
  /** O id de cada pessoa recusada na última reatribuição, por não participar do espaço. */
  readonly refused: readonly string[];
  readonly onConfirm: (candidates: readonly TaskCandidate[]) => Promise<void>;
  readonly onCancel: () => void;
}

interface RefusalProps {
  readonly problem: string;
  readonly refused: readonly string[];
}

/** O motivo da recusa e, quando o `task` diz quem não participa do espaço, o nome de cada pessoa. */
function Refusal({ problem, refused }: Readonly<RefusalProps>) {
  const { viewer, directory } = useTaskViewer();
  const people = refused.map((id): TaskCandidate => ({ kind: 'person', id }));
  const names = candidatesText({ candidates: people, directory, viewer });
  return (
    <p role="alert" className="small text-danger mb-0">
      {people.length === 0 ? problem : `${problem} Fora do espaço: ${names}.`}
    </p>
  );
}

interface ReassignFormProps extends Omit<ReassignDialogProps, 'task'> {
  readonly task: TaskData;
}

/** O formulário da janela, que começa pelos candidatos atuais da tarefa. */
function ReassignForm({
  task,
  busy,
  problem,
  refused,
  onConfirm,
  onCancel,
}: Readonly<ReassignFormProps>) {
  const [draft, setDraft] = useState<CandidatesDraft>(() =>
    draftOf(task.candidates),
  );
  useFormGuard({ value: draft });
  const chosen = chosenCandidates(draft);
  return (
    <ConfirmModal
      visible
      title={`Reatribuir: ${task.subject}`}
      confirmLabel="Reatribuir"
      busy={busy}
      confirmDisabled={chosen === null}
      onConfirm={() => (chosen === null ? undefined : onConfirm(chosen))}
      onCancel={onCancel}
    >
      <p className="small text-body-secondary">
        Quem assumiu a tarefa a solta. Qualquer um dos candidatos pode
        assumi-la.
      </p>
      <CandidatesFields
        draft={draft}
        current={task.candidates}
        refused={refused}
        onChange={setDraft}
      />
      {problem ? <Refusal problem={problem} refused={refused} /> : null}
    </ConfirmModal>
  );
}

/**
 * A janela de reatribuir a tarefa a qualquer membro ou a uma ou mais pessoas, papéis, grupos, cargos e unidades do
 * workspace ativo.
 */
export function ReassignDialog(props: Readonly<ReassignDialogProps>) {
  const { task } = props;
  if (task === null) {
    return null;
  }
  return <ReassignForm key={task.taskId} {...props} task={task} />;
}
