import type { CollectionItem } from '@/shared/process/collection-item';
import type { FieldCheck } from '@/shared/process/field-check';
import type { DataRow, FieldValues } from '@/shared/process/fields';
import type { FileReference, FileRules } from '@/shared/process/file-reference';
import type { DataItem, ListItemType } from '@/shared/process/item-values';
import type { StepInstance } from '@/shared/process/step-instance';
import type { TaskAttributes } from './task-attributes-contract';
import type { TaskBrief } from './task-brief-contract';
import type { TaskOwnership } from './task-candidates-contract';

/**
 * Onde a tarefa está: aberta, bloqueada pela pausa da execução, decidida, superada pelo processo, fechada ou vencida
 * (o prazo passou antes da decisão).
 */
export type TaskState =
  | 'open'
  | 'blocked'
  | 'decided'
  | 'superseded'
  | 'closed'
  | 'expired';

export const TASK_STATES: readonly TaskState[] = [
  'open',
  'blocked',
  'decided',
  'superseded',
  'closed',
  'expired',
];

/**
 * O responsável único que uma intervenção escolhe ao reabrir a etapa: uma pessoa, um papel do workspace ou qualquer
 * membro com a permissão.
 */
export type TaskAssigneeKind = 'person' | 'role' | 'anyone';

/** O responsável escolhido na intervenção: o id da pessoa ou do papel, e `null` em qualquer membro. */
export interface TaskAssignee {
  readonly kind: TaskAssigneeKind;
  readonly id: string | null;
}

/** A etapa reaberta sem responsável: qualquer membro com a permissão responde por ela. */
export const ANYONE: TaskAssignee = { kind: 'anyone', id: null };

/** Quem assumiu a tarefa e quando (ISO 8601). */
export interface TaskClaim {
  readonly personId: string;
  readonly claimedAt: string;
}

/** Como a etapa se resolve: concluindo ou escolhendo o caminho. */
export type TaskResolution = 'complete' | 'choose';

/** O que a pessoa faz com a tarefa: conclui, escolhe o caminho ou aciona uma exceção da etapa. */
export type DecisionAction = 'complete' | 'choose' | 'raise';

export type TaskFieldType =
  | 'text'
  | 'long-text'
  | 'number'
  | 'date'
  | 'choice'
  | 'checkbox'
  | 'list'
  | 'group'
  | 'file';

/** Um caminho que a etapa oferece. */
export interface TaskOption {
  readonly id: string;
  readonly name: string;
}

/** Uma exceção que a etapa aceita: a que interrompe fecha a etapa; a outra abre um caminho a mais e a etapa continua. */
export interface TaskException extends TaskOption {
  readonly interrupting: boolean;
}

/** Campo que a pessoa preenche ao decidir. */
export interface TaskField {
  readonly id: string;
  readonly label: string;
  readonly type: TaskFieldType;
  readonly required: boolean;
  /** Opções da lista; só o tipo `choice` tem. */
  readonly options?: readonly string[];
  /** Tipo dos itens; só o tipo `list` tem. */
  readonly itemType?: ListItemType;
  /** Subcampos que se repetem em cada linha; só o tipo `group` tem (ADR 0041). */
  readonly fields?: readonly TaskField[];
  readonly file?: FileRules;
  /** Conferência do valor numa API; só o campo `text` de primeiro nível tem (ADR 0054). */
  readonly check?: FieldCheck;
  /** Nome do campo na regra de exibição; só vem no formulário com regra. */
  readonly key?: string;
  /** Regra em CEL que diz se o campo aparece (ADR 0019); só vem quando o campo tem uma. */
  readonly visibleWhen?: string;
}

/** Valor de um campo na decisão: texto, número, caixa marcada, nada, os itens da lista de valores ou as linhas do grupo. */
export type TaskValue =
  | string
  | number
  | boolean
  | null
  | readonly DataItem[]
  | readonly DataRow[]
  | FileReference;

export interface TaskDecisionData {
  readonly action: DecisionAction;
  readonly exits: readonly string[];
  readonly values: Readonly<Record<string, TaskValue>>;
  readonly note: string | null;
  readonly exception: string | null;
  readonly decidedBy: string;
  readonly decidedAt: string;
  /** Ids dos campos concluídos sem a conferência por API; ausente quando todos foram conferidos. */
  readonly uncheckedFields?: readonly string[];
}

/**
 * A tarefa humana como o serviço `task` a devolve, sem dado técnico do motor. O `taskId` tem a forma
 * `<runId>.<activationId>`.
 */
export interface TaskData extends TaskAttributes, TaskOwnership, TaskBrief {
  readonly taskId: string;
  /** A revisão lida, enviada em `If-Match` para devolver, reatribuir ou priorizar. */
  readonly revision: number;
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly step: string;
  readonly stepName: string;
  readonly state: TaskState;
  /** O tipo do bloco da etapa (`task`, `approval`, `decision`...), como o contrato o nomeia. */
  readonly nodeKind: string;
  readonly resolution: TaskResolution;
  readonly choices: readonly TaskOption[];
  readonly exceptions: readonly TaskException[];
  readonly fields: readonly TaskField[];
  /** Os valores com que os campos começam, calculados pelo processo, pelo id do campo; vazio sem nenhum calculado. */
  readonly initialValues: FieldValues;
  /** A decisão tomada; `null` enquanto ninguém decidiu. */
  readonly decision: TaskDecisionData | null;
  /** Desde quando a tarefa espera (ISO 8601). */
  readonly openedAt: string;
  /** Por que o processo recusou a última decisão, quando recusou; a tarefa volta a esperar. */
  readonly rejection: string | null;
  /** Quem assumiu a tarefa; `null` enquanto ela está livre. */
  readonly claim: TaskClaim | null;
  /** Até quando a tarefa espera a decisão (ISO 8601); `null` sem prazo. */
  readonly dueAt: string | null;
  /** O item do "para cada" que a tarefa resolve; sem ele, a tarefa não é de um item. */
  readonly item?: CollectionItem;
  /** O texto que explica a tarefa, como o que desfazer numa tarefa de compensação; sem ele, a tarefa não tem descrição. */
  readonly description?: string;
  /** A instância da etapa que se repete que a tarefa resolve; sem ela, a etapa não se repete. */
  readonly repetition?: StepInstance;
}

/**
 * O recibo da decisão: gravada, a caminho do processo. A tarefa fica `decided`, ou continua `open` depois de uma
 * exceção que não interrompe a etapa.
 */
export interface DecisionReceipt {
  readonly taskId: string;
  readonly state: 'decided' | 'open';
  readonly decision: TaskDecisionData;
}
