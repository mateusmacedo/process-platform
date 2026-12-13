import type { UnknownRecord } from '@/shared/process/stored-values';

/** Cor de etiqueta e de tipo de cartão no contrato do serviço `board`. */
export type BoardColor =
  | 'danger'
  | 'warning'
  | 'success'
  | 'info'
  | 'primary'
  | 'secondary';

/** Regra do quadro, pelo nome do contrato. */
export type BoardRuleName =
  | 'parentWaitsChildren'
  | 'parentFollowsChildren'
  | 'doneWaitsProcess'
  | 'processEndMovesCard'
  | 'doneWaitsBlockers'
  | 'childInherits';

/** Valor de um campo do tipo do cartão: texto (inclusive data `AAAA-MM-DD` e opção da lista), número ou sim e não. */
export type CardFieldValue = string | number | boolean;

/** Valores dos campos pelo nome; na escrita, `null` tira o valor do campo. */
export type CardFieldChanges = Readonly<Record<string, CardFieldValue | null>>;

export interface LabelData {
  readonly id: string;
  readonly name: string;
  readonly color: BoardColor;
}

export interface CardTypeData extends LabelData {
  /** Recorte de JSON Schema dos campos do tipo, como o serviço guardou. */
  readonly fields: UnknownRecord;
  readonly cardCount: number;
  readonly revision: number;
}

/** O quadro como a lista e os comandos de política devolvem. */
export interface BoardSummary {
  readonly id: string;
  readonly name: string;
  readonly codePrefix: string;
  readonly rules: readonly BoardRuleName[];
  readonly doneColumnId: string | null;
  readonly labels: readonly LabelData[];
  readonly cardCount: number;
  readonly revision: number;
}

/** Limite de cartões da coluna; com `strict`, o serviço recusa a entrada além dele. */
export interface WipData {
  readonly limit: number;
  readonly strict: boolean;
}

export interface ColumnData {
  readonly id: string;
  readonly name: string;
  readonly wip: WipData | null;
  readonly hidden: boolean;
  readonly locked: boolean;
  readonly cardCount: number;
  readonly revision: number;
}

/** O quadro aberto: o resumo, as colunas na ordem da tela e o catálogo de tipos. */
export interface BoardDetails extends BoardSummary {
  readonly columns: readonly ColumnData[];
  readonly cardTypes: readonly CardTypeData[];
}

export interface ChecklistItemData {
  readonly id: string;
  readonly text: string;
  readonly done: boolean;
}

/** O arquivamento do cartão: quando, e qual cartão foi arquivado e o levou junto (ele mesmo, se foi o escolhido). */
export interface ArchivedData {
  readonly at: string;
  readonly rootId: string;
}

/** Filhos do cartão e quantos estão na coluna de conclusão. */
export interface ChildrenCount {
  readonly total: number;
  readonly done: number;
}

/** A espera aguarda a vaga na fila da coluna (`waiting`) ou o prazo venceu sem vaga (`expired`). */
export type CapacityWaitState = 'waiting' | 'expired';

/**
 * A espera por vaga do cartão na coluna do marco, cheia pelo limite rígido: o marco, a execução que o pediu, a
 * chegada à fila e o prazo (ISO 8601).
 */
export interface CapacityWaitData {
  readonly columnId: string;
  readonly milestone: string;
  readonly runId: string;
  readonly since: string;
  readonly deadline: string;
  readonly state: CapacityWaitState;
}

export interface CardData {
  readonly id: string;
  readonly boardId: string;
  readonly columnId: string;
  readonly number: number;
  readonly code: string;
  readonly title: string;
  readonly description: string;
  readonly typeId: string | null;
  readonly fields: UnknownRecord;
  readonly labelIds: readonly string[];
  readonly dueDate: string | null;
  readonly dueDone: boolean;
  readonly checklist: readonly ChecklistItemData[];
  readonly assigneeId: string | null;
  readonly attachmentCount: number;
  readonly parentId: string | null;
  readonly blockedBy: readonly string[];
  readonly relatedCardIds: readonly string[];
  readonly children: ChildrenCount;
  /** `null` nas colunas; preenchido no cartão arquivado. */
  readonly archived: ArchivedData | null;
  /** A execução reservada para o cartão, enquanto ela não se encerra. */
  readonly runId: string | null;
  /** O início da execução reservada foi pedido e ainda não chegou ao serviço `run`. */
  readonly startPending: boolean;
  /** A tarefa de outro cartão que este cartão filho executa, no formato `<runId>.<activationId>`. */
  readonly delegatedTaskId: string | null;
  /** A espera por vaga na coluna do marco; `null` sem espera. */
  readonly capacityWait: CapacityWaitData | null;
  readonly revision: number;
}

export interface Page<T> {
  readonly items: readonly T[];
  /** Cursor da página seguinte; `null` na última. */
  readonly nextCursor: string | null;
}
