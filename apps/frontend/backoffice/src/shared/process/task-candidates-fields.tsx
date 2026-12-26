import { CFormSelect } from '@coreui/react';
import { type CSSProperties, useId } from 'react';

import {
  MAX_TASK_CANDIDATES,
  type TaskCandidate,
} from '@/shared/api/task-candidates-contract';
import { CheckField } from '@/shared/ui/check-field';
import { ErrorState, LoadingState } from '@/shared/ui/states';

import {
  type CandidatesDraft,
  candidateOptionsOf,
  isChosen,
  withToggled,
} from './task-candidates-draft';
import {
  CANDIDATE_KIND_LABELS,
  type NamedCandidateKind,
} from './task-candidates-text';
import {
  type DirectoryEntry,
  useWorkspaceDirectory,
} from './workspace-directory';

const ANYONE = 'anyone';
const CHOSEN = 'chosen';

/** Os tipos de candidato, na ordem da tela. */
const KINDS: readonly NamedCandidateKind[] = [
  'person',
  'role',
  'group',
  'position',
  'unit',
];

/** WHY: um espaço pode ter centenas de membros; cada lista rola dentro da janela para os botões não saírem da vista. */
const LIST_STYLE: CSSProperties = { maxHeight: '25vh' };

function countText(count: number): string {
  if (count === 0) {
    return 'Nenhum candidato escolhido.';
  }
  return count === 1
    ? '1 candidato escolhido.'
    : `${count} candidatos escolhidos.`;
}

interface KindFieldProps {
  readonly kind: NamedCandidateKind;
  readonly options: readonly DirectoryEntry[];
  readonly chosen: readonly TaskCandidate[];
  readonly refused: readonly string[];
  readonly onToggle: (candidate: TaskCandidate) => void;
}

const NONE_REFUSED: readonly string[] = [];

/** As caixas de um tipo de candidato; o tipo que o espaço não tem não aparece. */
function KindField({
  kind,
  options,
  chosen,
  refused,
  onToggle,
}: Readonly<KindFieldProps>) {
  const baseId = useId();
  if (options.length === 0) {
    return null;
  }
  return (
    <fieldset className="mb-3">
      <legend className="fs-6">{CANDIDATE_KIND_LABELS[kind].plural}</legend>
      <div
        className="border rounded overflow-auto px-3 py-2"
        style={LIST_STYLE}
      >
        {options.map(({ id, name }) => {
          const candidate: TaskCandidate = { kind, id };
          const checked = isChosen({ chosen, candidate });
          return (
            <CheckField
              key={id}
              id={`${baseId}-${id}`}
              label={name}
              checked={checked}
              invalid={checked && kind === 'person' && refused.includes(id)}
              onChange={() => onToggle(candidate)}
            />
          );
        })}
      </div>
    </fieldset>
  );
}

export interface CandidatesFieldsProps {
  readonly draft: CandidatesDraft;
  /** Os candidatos que a tarefa tem ao abrir a janela. */
  readonly current: readonly TaskCandidate[];
  /** O id de cada pessoa que o `task` recusou no último pedido, por não participar do espaço. */
  readonly refused: readonly string[];
  readonly onChange: (draft: CandidatesDraft) => void;
}

export interface CandidateChoicesProps {
  readonly chosen: readonly TaskCandidate[];
  /** Os candidatos que continuam nas listas mesmo que o espaço não os tenha mais. */
  readonly current: readonly TaskCandidate[];
  /** O id de cada pessoa que o `task` recusou no último pedido. */
  readonly refused?: readonly string[];
  /** Quantos candidatos a tela escolhe fora destas listas; contam no total e no teto. */
  readonly chosenElsewhere?: number;
  readonly onChange: (chosen: readonly TaskCandidate[]) => void;
}

/** As pessoas, os papéis e os agrupamentos do espaço para marcar, com quantos já foram escolhidos. */
export function CandidateChoices({
  chosen,
  current,
  refused = NONE_REFUSED,
  chosenElsewhere = 0,
  onChange,
}: Readonly<CandidateChoicesProps>) {
  const reading = useWorkspaceDirectory();
  if (reading.kind === 'loading') {
    return <LoadingState label="Carregando quem está no espaço…" rows={3} />;
  }
  if (reading.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar quem está no espaço."
        detail={reading.message}
        onRetry={reading.retry}
      />
    );
  }
  if (reading.kind === 'unavailable') {
    return (
      <p className="small text-body-secondary">
        A lista do espaço não está disponível nesta tela.
      </p>
    );
  }
  const { directory } = reading;
  const total = chosen.length + chosenElsewhere;
  return (
    <>
      {KINDS.map((kind) => (
        <KindField
          key={kind}
          kind={kind}
          options={candidateOptionsOf({ directory, kind, current })}
          chosen={chosen}
          refused={refused}
          onToggle={(candidate) => onChange(withToggled({ chosen, candidate }))}
        />
      ))}
      <p className="small text-body-secondary mb-2" aria-live="polite">
        {countText(total)}
      </p>
      {total > MAX_TASK_CANDIDATES ? (
        <p role="alert" className="small text-danger mb-2">
          Uma tarefa tem até {MAX_TASK_CANDIDATES} candidatos.
        </p>
      ) : null}
    </>
  );
}

/**
 * A escolha dos candidatos de uma tarefa: qualquer membro, ou uma ou mais pessoas, papéis, grupos, cargos e unidades do
 * workspace ativo.
 */
export function CandidatesFields({
  draft,
  current,
  refused,
  onChange,
}: Readonly<CandidatesFieldsProps>) {
  const destinationId = useId();
  return (
    <>
      <CFormSelect
        id={destinationId}
        label="Para quem"
        className="mb-3"
        value={draft.anyone ? ANYONE : CHOSEN}
        onChange={(event) =>
          onChange({ ...draft, anyone: event.target.value === ANYONE })
        }
      >
        <option value={ANYONE}>Qualquer membro com a permissão</option>
        <option value={CHOSEN}>Candidatos escolhidos</option>
      </CFormSelect>
      {draft.anyone ? null : (
        <CandidateChoices
          chosen={draft.chosen}
          current={current}
          refused={refused}
          onChange={(chosen) => onChange({ ...draft, chosen })}
        />
      )}
    </>
  );
}
