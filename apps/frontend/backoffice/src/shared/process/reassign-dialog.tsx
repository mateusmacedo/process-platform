import { CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import type {
  TaskAssignee,
  TaskAssigneeKind,
  TaskData,
} from '@/shared/api/task-contract';
import {
  type DirectoryEntry,
  useWorkspaceDirectory,
} from '@/shared/process/workspace-directory';
import { ConfirmModal } from '@/shared/ui/confirm-modal';

interface DestinationOption {
  readonly value: TaskAssigneeKind;
  readonly label: string;
}

const DESTINATIONS: readonly DestinationOption[] = [
  { value: 'anyone', label: 'Qualquer membro com a permissão' },
  { value: 'role', label: 'Um papel do espaço' },
  { value: 'person', label: 'Uma pessoa do espaço' },
];

const CHOSEN_LABEL: Readonly<Record<'role' | 'person', string>> = {
  role: 'Papel',
  person: 'Pessoa',
};

const CHOSEN_PLACEHOLDER: Readonly<Record<'role' | 'person', string>> = {
  role: 'Escolha o papel',
  person: 'Escolha a pessoa',
};

function isDestination(value: string): value is TaskAssigneeKind {
  return DESTINATIONS.some((option) => option.value === value);
}

/** O destino escolhido, pronto para o pedido; `null` enquanto falta o papel ou a pessoa. */
function chosenAssignee(draft: TaskAssignee): TaskAssignee | null {
  if (draft.kind === 'anyone') {
    return { kind: 'anyone', id: null };
  }
  return draft.id === null ? null : draft;
}

interface ChosenSelectProps {
  readonly kind: 'role' | 'person';
  readonly id: string | null;
  readonly onChoose: (id: string) => void;
}

/** O papel ou a pessoa do destino, entre os do workspace ativo. */
function ChosenSelect({ kind, id, onChoose }: Readonly<ChosenSelectProps>) {
  const selectId = useId();
  const reading = useWorkspaceDirectory();
  let entries: readonly DirectoryEntry[] = [];
  if (reading.kind === 'ready') {
    entries =
      kind === 'role' ? reading.directory.roles : reading.directory.people;
  }
  let help: string | undefined;
  if (reading.kind === 'loading') {
    help = 'Carregando os papéis e as pessoas do espaço…';
  } else if (reading.kind === 'failed') {
    help = `Não foi possível carregar os papéis e as pessoas do espaço. ${reading.message}`;
  }
  return (
    <CFormSelect
      id={selectId}
      label={CHOSEN_LABEL[kind]}
      className="mb-2"
      value={id ?? ''}
      text={help}
      disabled={reading.kind !== 'ready'}
      onChange={(event) => onChoose(event.target.value)}
    >
      <option value="" disabled>
        {CHOSEN_PLACEHOLDER[kind]}
      </option>
      {entries.map((entry) => (
        <option key={entry.id} value={entry.id}>
          {entry.name}
        </option>
      ))}
    </CFormSelect>
  );
}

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
  const destinationId = useId();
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
      <CFormSelect
        id={destinationId}
        label="Para quem"
        className="mb-2"
        value={draft.kind}
        onChange={(event) => {
          const kind = event.target.value;
          if (isDestination(kind)) {
            setDraft({ kind, id: null });
          }
        }}
      >
        {DESTINATIONS.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </CFormSelect>
      {draft.kind === 'anyone' ? null : (
        <ChosenSelect
          kind={draft.kind}
          id={draft.id}
          onChoose={(id) => setDraft({ kind: draft.kind, id })}
        />
      )}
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
