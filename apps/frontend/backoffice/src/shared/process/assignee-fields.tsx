import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type {
  TaskAssignee,
  TaskAssigneeKind,
} from '@/shared/api/task-contract';

import {
  type DirectoryEntry,
  useWorkspaceDirectory,
} from './workspace-directory';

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
export function chosenAssignee(draft: TaskAssignee): TaskAssignee | null {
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

export interface AssigneeFieldsProps {
  readonly draft: TaskAssignee;
  readonly onChange: (draft: TaskAssignee) => void;
}

/** A escolha do responsável de uma tarefa: qualquer membro, um papel ou uma pessoa do workspace ativo. */
export function AssigneeFields({
  draft,
  onChange,
}: Readonly<AssigneeFieldsProps>) {
  const destinationId = useId();
  return (
    <>
      <CFormSelect
        id={destinationId}
        label="Para quem"
        className="mb-2"
        value={draft.kind}
        onChange={(event) => {
          const kind = event.target.value;
          if (isDestination(kind)) {
            onChange({ kind, id: null });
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
          onChoose={(id) => onChange({ kind: draft.kind, id })}
        />
      )}
    </>
  );
}
