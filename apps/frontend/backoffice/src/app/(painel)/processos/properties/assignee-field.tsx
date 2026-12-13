import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';
import {
  type DirectoryEntry,
  type DirectoryReading,
  useWorkspaceDirectory,
} from '@/shared/process/workspace-directory';
import type { Assignee, AssigneeKind, BlockData } from '../model/blocks';
import { type BlockField, FIELD_LABEL } from '../model/conversion';
import type { ChoiceOption, FieldProps } from './field-controls';

/** A forma no seletor: as que o documento grava e "qualquer membro", que é a falta do responsável. */
type AssigneeMode = AssigneeKind | 'anyone';

/** As formas que pedem uma segunda escolha, na lista do workspace. */
type ChosenKind = Exclude<AssigneeKind, 'card-assignee'>;

const ANYONE = 'anyone';

const MODES: readonly ChoiceOption<AssigneeMode>[] = [
  { value: ANYONE, label: 'Qualquer membro com a permissão' },
  { value: 'role', label: 'Um papel do espaço' },
  { value: 'person', label: 'Uma pessoa do espaço' },
  { value: 'card-assignee', label: 'O responsável do cartão' },
];

const MODE_HELP: Readonly<Record<AssigneeMode, string>> = {
  anyone: 'Quem pode decidir tarefas neste espaço pode assumir a tarefa.',
  role: 'Quem tem o papel neste espaço pode assumir a tarefa.',
  person: 'Só a pessoa escolhida recebe a tarefa.',
  'card-assignee':
    'A tarefa vai para a pessoa responsável pelo cartão quando a execução começa.',
};

interface ChosenText {
  readonly label: string;
  readonly placeholder: string;
  readonly loading: string;
  readonly empty: string;
  /** O id gravado enquanto a lista não chegou. */
  readonly chosen: string;
  /** O id gravado que a lista do workspace não tem mais. */
  readonly missing: string;
}

const CHOSEN_TEXT: Readonly<Record<ChosenKind, ChosenText>> = {
  role: {
    label: 'Papel',
    placeholder: 'Escolha o papel',
    loading: 'Carregando os papéis do espaço…',
    empty: 'Este espaço ainda não tem papéis.',
    chosen: 'Papel escolhido',
    missing: 'Papel que não está mais neste espaço',
  },
  person: {
    label: 'Pessoa',
    placeholder: 'Escolha a pessoa',
    loading: 'Carregando as pessoas do espaço…',
    empty: 'Este espaço ainda não tem membros.',
    chosen: 'Pessoa escolhida',
    missing: 'Pessoa que não participa mais deste espaço',
  },
};

const UNAVAILABLE_HELP =
  'Os papéis e as pessoas vêm do espaço de trabalho ativo.';

/** Os campos do bloco que guardam um responsável: o da tarefa, o da reatribuição no vencimento e o da compensação. */
type AssigneeKey = 'assignee' | 'expiryAssignee' | 'compensationAssignee';

function assigneeKeyOf(field: BlockField): AssigneeKey {
  if (field === 'expiryAssignee' || field === 'compensationAssignee') {
    return field;
  }
  return 'assignee';
}

/**
 * A forma que vale quando o campo está ausente: "qualquer membro" no responsável da tarefa e da reatribuição, e o
 * responsável do cartão na compensação.
 */
function absentModeOf(key: AssigneeKey): AssigneeMode {
  return key === 'compensationAssignee' ? 'card-assignee' : ANYONE;
}

/** As formas que o campo oferece; a compensação não tem "qualquer membro", porque a falta já vale o responsável do cartão. */
function modesOf(key: AssigneeKey): readonly ChoiceOption<AssigneeMode>[] {
  return key === 'compensationAssignee'
    ? MODES.filter((option) => option.value !== ANYONE)
    : MODES;
}

const COMPENSATION_CARD_HELP =
  'A tarefa de desfazer vai para a pessoa responsável pelo cartão quando o processo é cancelado.';

interface ModeChoiceParams {
  readonly key: AssigneeKey;
  readonly mode: AssigneeMode;
}

function helpOf({ key, mode }: ModeChoiceParams): string {
  if (key === 'compensationAssignee' && mode === 'card-assignee') {
    return COMPENSATION_CARD_HELP;
  }
  return MODE_HELP[mode];
}

/** O responsável de uma forma recém-escolhida: sem a escolha da anterior, e nenhum para a forma que vale na falta. */
function assigneeOf({ key, mode }: ModeChoiceParams): Assignee | undefined {
  if (mode === ANYONE || mode === absentModeOf(key)) {
    return undefined;
  }
  return { kind: mode };
}

/** Trocar a forma apaga a escolha da anterior; "qualquer membro" tira o responsável. */
export function assigneePatch(mode: AssigneeMode): Partial<BlockData> {
  return { assignee: assigneeOf({ key: 'assignee', mode }) };
}

function chosenKindOf(assignee: Assignee | undefined): ChosenKind | null {
  if (assignee?.kind === 'role' || assignee?.kind === 'person') {
    return assignee.kind;
  }
  return null;
}

interface EntriesParams {
  readonly reading: DirectoryReading;
  readonly kind: ChosenKind;
}

function entriesOf({
  reading,
  kind,
}: EntriesParams): readonly DirectoryEntry[] {
  if (reading.kind !== 'ready') {
    return [];
  }
  return kind === 'role' ? reading.directory.roles : reading.directory.people;
}

interface HelpParams {
  readonly reading: DirectoryReading;
  readonly text: ChosenText;
  readonly entries: readonly DirectoryEntry[];
}

function listHelp({ reading, text, entries }: HelpParams): string | undefined {
  if (reading.kind === 'unavailable') {
    return UNAVAILABLE_HELP;
  }
  if (reading.kind === 'loading') {
    return text.loading;
  }
  if (reading.kind === 'ready' && entries.length === 0) {
    return text.empty;
  }
  return undefined;
}

interface ChosenAssigneeSelectProps {
  readonly kind: ChosenKind;
  readonly id: string | undefined;
  readonly onChoose: (id: string) => void;
}

/** O papel ou a pessoa, entre os do workspace ativo; a lista é lida na primeira vez que o seletor aparece. */
function ChosenAssigneeSelect({
  kind,
  id,
  onChoose,
}: Readonly<ChosenAssigneeSelectProps>) {
  const selectId = useId();
  const reading = useWorkspaceDirectory();
  const text = CHOSEN_TEXT[kind];
  const entries = entriesOf({ reading, kind });
  const listed = entries.some((entry) => entry.id === id);
  const unlisted = id !== undefined && !listed;
  const unlistedLabel = reading.kind === 'ready' ? text.missing : text.chosen;
  return (
    <div className="mb-3">
      <CFormSelect
        id={selectId}
        label={text.label}
        value={id ?? ''}
        disabled={reading.kind !== 'ready'}
        text={listHelp({ reading, text, entries })}
        onChange={(event) => onChoose(event.target.value)}
      >
        <option value="" disabled>
          {text.placeholder}
        </option>
        {unlisted ? <option value={id}>{unlistedLabel}</option> : null}
        {entries.map((entry) => (
          <option key={entry.id} value={entry.id}>
            {entry.name}
          </option>
        ))}
      </CFormSelect>
      {reading.kind === 'failed' ? (
        <div role="alert" className="small mt-1">
          <p className="text-danger mb-1">
            Não foi possível carregar os papéis e as pessoas do espaço.{' '}
            {reading.message}
          </p>
          <CButton
            size="sm"
            color="primary"
            variant="outline"
            type="button"
            onClick={reading.retry}
          >
            Tentar de novo
          </CButton>
        </div>
      ) : null}
    </div>
  );
}

function isMode(value: string): value is AssigneeMode {
  return MODES.some((option) => option.value === value);
}

/**
 * Quem responde pela tarefa humana ou pela aprovação: qualquer membro com a permissão, um papel ou uma pessoa do
 * workspace ativo, pelo id, ou o responsável do cartão. O papel em texto (e a raia) continua só descritivo. O mesmo
 * controle escolhe o responsável da reatribuição no vencimento (`expiryAssignee`) e o de quem desfaz a etapa no
 * cancelamento (`compensationAssignee`, que sem escolha vale o responsável do cartão).
 */
export function AssigneeField({ field, node, update }: Readonly<FieldProps>) {
  const id = useId();
  const key = assigneeKeyOf(field);
  const assignee = node.data[key];
  const mode: AssigneeMode = assignee?.kind ?? absentModeOf(key);
  const chosenKind = chosenKindOf(assignee);
  return (
    <>
      <div className="mb-3">
        <CFormSelect
          id={id}
          label={FIELD_LABEL[key]}
          value={mode}
          text={helpOf({ key, mode })}
          onChange={(event) => {
            const chosen = event.target.value;
            if (isMode(chosen)) {
              update({ [key]: assigneeOf({ key, mode: chosen }) });
            }
          }}
        >
          {modesOf(key).map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </CFormSelect>
      </div>
      {chosenKind === null ? null : (
        <ChosenAssigneeSelect
          key={chosenKind}
          kind={chosenKind}
          id={assignee?.id}
          onChoose={(chosenId) =>
            update({ [key]: { kind: chosenKind, id: chosenId } })
          }
        />
      )}
    </>
  );
}
