import type { CardActivity } from './card-activity';
import type { CardAttachment, CardComment, CardRelation } from './card-extras';
import type { CardFieldDefinition, CardFieldValue } from './card-field-types';

/** Item do checklist de um card; o id só precisa ser único dentro do card. */
export interface ChecklistItem {
  readonly id: string;
  readonly text: string;
  readonly done: boolean;
}

/** Pessoa que pode ser responsável pelos cards do quadro. */
export interface BoardPerson {
  readonly id: string;
  readonly name: string;
}

/** A execução do processo reservada para o card no serviço `board`, enquanto ela não se encerra. */
export interface CardRunRef {
  readonly runId: string;
  /** O início foi pedido e ainda não chegou ao serviço `run`. */
  readonly startPending: boolean;
}

/** A espera aguarda a vaga na fila da coluna (`waiting`) ou o prazo venceu sem vaga (`expired`). */
export type CardCapacityWaitState = 'waiting' | 'expired';

/**
 * A espera do card por vaga na coluna do marco, cheia pelo limite rígido, como o `board` a guarda; a ocupação e o
 * limite vêm das colunas que a tela tem.
 */
export interface CardCapacityWait {
  readonly columnId: string;
  readonly milestone: string;
  readonly runId: string;
  /** Chegada à fila da coluna (ISO 8601). */
  readonly since: string;
  /** Prazo da espera (ISO 8601). */
  readonly deadline: string;
  readonly state: CardCapacityWaitState;
}

/** Filhos diretos do card e quantos deles estão na coluna de conclusão, como o serviço conta. */
export interface ChildCount {
  readonly total: number;
  readonly done: number;
}

/** Card do quadro sem saber o que representa: identidade, texto e os dados genéricos de qualquer quadro. */
export interface BoardCard {
  readonly id: string;
  readonly title: string;
  readonly description?: string;
  /** Card pai na hierarquia; pai e filho podem estar em colunas diferentes. */
  readonly parentId?: string;
  /** Número sequencial no quadro, que forma o código (`QD-12`); só dado de entrada chega sem ele. */
  readonly number?: number;
  readonly labelIds?: readonly string[];
  /** Data do prazo, no formato `AAAA-MM-DD`. */
  readonly dueDate?: string;
  readonly dueDone?: boolean;
  readonly checklist?: readonly ChecklistItem[];
  /** Histórico do card, do mais antigo para o mais recente. */
  readonly activity?: readonly CardActivity[];
  readonly assigneeId?: string;
  /** Tipo do catálogo do quadro; sem ele, o card é do tipo padrão. */
  readonly typeId?: string;
  /** Do mais antigo para o mais recente. */
  readonly comments?: readonly CardComment[];
  readonly attachments?: readonly CardAttachment[];
  /** A execução em curso do processo deste card; a execução em si é lida do serviço `run`. */
  readonly run?: CardRunRef;
  readonly blockedBy?: readonly string[];
  /** A tarefa de outro card que este card filho executa, no formato `<runId>.<activationId>`. */
  readonly delegatedTaskId?: string;
  /** A espera por vaga na coluna do marco que o processo pediu. */
  readonly capacityWait?: CardCapacityWait;
  readonly relations?: readonly CardRelation[];
  /** Valores dos campos do tipo do card, pelo nome do campo; o campo sem valor fica de fora. */
  readonly fields?: Readonly<Record<string, CardFieldValue>>;
  /** Contagem dos filhos feita pelo serviço; só o card lido do serviço tem, porque a tela não lê todos os cards. */
  readonly children?: ChildCount;
  /** Cards de outros quadros relacionados a este, pelo id; o detalhe de cada um é lido à parte. Só o card do serviço. */
  readonly relatedCardIds?: readonly string[];
  /** Quantos anexos o card tem; a lista é lida à parte. Só o card lido do serviço tem. */
  readonly attachmentCount?: number;
}

/** Coluna do quadro; a ordem de `cards` é a ordem na tela. */
export interface BoardLane {
  readonly id: string;
  readonly title: string;
  readonly cards: readonly BoardCard[];
  /**
   * A coluna usa limite de cards; desligado, o menu da coluna não oferece o limite. A coluna que já tem `wipLimit`
   * conta como ligada, e a coluna de conclusão nunca usa limite.
   */
  readonly wipEnabled?: boolean;
  /** Máximo de cards esperado na coluna (o limite de WIP); sem `wipStrict`, passar dele só gera destaque. */
  readonly wipLimit?: number;
  /**
   * Com o limite, a coluna cheia recusa a entrada de card movido por pessoa e pelas regras do quadro. O marco do
   * processo segue a opção do vínculo: espera a vaga, ou entra acima do limite e o histórico do card registra a
   * entrada.
   */
  readonly wipStrict?: boolean;
  /** Fora da tela até alguém mostrar de novo; os cards continuam no quadro. */
  readonly hidden?: boolean;
  /** Não recebe nem solta cards, e a ordem deles não muda; editar o conteúdo dos cards continua valendo. */
  readonly locked?: boolean;
  /** Total de cards da coluna no servidor; com a leitura paginada, `cards` pode ter só uma parte deles. */
  readonly cardCount?: number;
  /** A leitura paginada dos cards da coluna; só o quadro que vem do serviço `board` tem. */
  readonly page?: LanePage;
}

/** Onde está a leitura dos cards da coluna: lendo, pronta (com ou sem mais páginas) ou com falha. */
export type LanePage =
  | { readonly kind: 'loading' }
  | { readonly kind: 'ready'; readonly hasMore: boolean }
  | { readonly kind: 'failed'; readonly message: string };

export type LabelColor =
  | 'danger'
  | 'warning'
  | 'success'
  | 'info'
  | 'primary'
  | 'secondary';

/** Etiqueta do catálogo do quadro; os cards guardam só o id. */
export interface BoardLabel {
  readonly id: string;
  readonly name: string;
  readonly color: LabelColor;
}

/** Tipo de card do catálogo do quadro, como "Pedido" ou "Patrimônio"; os cards guardam só o id. */
export interface BoardCardType {
  readonly id: string;
  readonly name: string;
  readonly color: LabelColor;
  /** Campos do tipo, na ordem da tela; só o tipo lido do serviço tem. */
  readonly fields?: readonly CardFieldDefinition[];
  /** Cards do tipo, contando os arquivados; o tipo em uso não sai do catálogo. */
  readonly cardCount?: number;
}

/** Card que saiu do quadro arquivado, com a coluna de onde saiu para voltar a ela. */
export interface ArchivedCard {
  readonly card: BoardCard;
  readonly laneId: string;
}

/** Um arquivamento: o card escolhido (o primeiro da lista) e os descendentes, que saem e voltam juntos. */
export interface ArchiveEntry {
  readonly id: string;
  readonly archivedAt: string;
  readonly cards: readonly ArchivedCard[];
}

/** Regras opcionais do quadro; ausente vale desligada. Todas, menos `childInherits`, dependem da coluna de conclusão. */
export interface BoardRules {
  /** O pai não entra na coluna de conclusão com filha fora dela. */
  readonly parentWaitsChildren?: boolean;
  /** A última filha concluída leva o pai para a coluna de conclusão. */
  readonly parentFollowsChildren?: boolean;
  /** O card com processo em andamento não entra na coluna de conclusão. */
  readonly doneWaitsProcess?: boolean;
  /** O processo concluído leva o card para a coluna de conclusão. */
  readonly processEndMovesCard?: boolean;
  /** O card com bloqueador pendente não entra na coluna de conclusão. */
  readonly doneWaitsBlockers?: boolean;
  /** O card filho novo herda o responsável e as etiquetas do pai. */
  readonly childInherits?: boolean;
}

/** Configuração própria de cada quadro. */
export interface BoardConfig {
  /** Prefixo do código dos cards (`QD` em `QD-12`). */
  readonly keyPrefix: string;
  readonly archiveLaneHidden?: boolean;
  readonly people?: readonly BoardPerson[];
  /** Tipos de card do quadro; o card sem tipo é do tipo padrão, "Cartão". */
  readonly cardTypes?: readonly BoardCardType[];
  /** Coluna que conta como concluída no progresso dos filhos de um card. */
  readonly doneLaneId?: string;
  readonly rules?: BoardRules;
}

/** O quadro inteiro: colunas, arquivados, etiquetas, configuração e o próximo número de card, que nunca volta atrás. */
export interface Board {
  readonly lanes: readonly BoardLane[];
  /** Do arquivamento mais recente para o mais antigo. */
  readonly archive: readonly ArchiveEntry[];
  readonly labels: readonly BoardLabel[];
  readonly nextNumber: number;
  readonly config: BoardConfig;
}

export interface CardLocation {
  readonly lane: BoardLane;
  readonly laneIndex: number;
  readonly card: BoardCard;
  readonly cardIndex: number;
}

export interface FindCardParams {
  readonly lanes: readonly BoardLane[];
  readonly cardId: string;
}

export function findCard(params: FindCardParams): CardLocation | undefined {
  const { lanes, cardId } = params;
  for (const [laneIndex, lane] of lanes.entries()) {
    const cardIndex = lane.cards.findIndex((card) => card.id === cardId);
    const card = lane.cards[cardIndex];
    if (card) {
      return { lane, laneIndex, card, cardIndex };
    }
  }
  return undefined;
}

/** Quantos cards a coluna tem: o total do serviço, quando a leitura é paginada, ou os cards na tela. */
export function laneCardCount(lane: BoardLane): number {
  return lane.cardCount ?? lane.cards.length;
}

/** Todos os cards do quadro, coluna por coluna, na ordem da tela. */
export function allCards(lanes: readonly BoardLane[]): readonly BoardCard[] {
  return lanes.flatMap((lane) => lane.cards);
}

/** Coluna em que cada card está, pelo id do card. */
export function laneOfCards(board: Board): ReadonlyMap<string, string> {
  const laneOf = new Map<string, string>();
  for (const lane of board.lanes) {
    for (const card of lane.cards) {
      laneOf.set(card.id, lane.id);
    }
  }
  return laneOf;
}

export interface UpdateCardInParams {
  readonly lanes: readonly BoardLane[];
  readonly cardId: string;
  readonly update: (card: BoardCard) => BoardCard;
}

/** Aplica `update` ao card; card inexistente ou `update` que devolve o mesmo card mantêm o próprio `lanes`. */
export function updateCardIn(params: UpdateCardInParams): readonly BoardLane[] {
  const { lanes, cardId, update } = params;
  const location = findCard({ lanes, cardId });
  if (!location) {
    return lanes;
  }
  const next = update(location.card);
  if (next === location.card) {
    return lanes;
  }
  const cards = [...location.lane.cards];
  cards[location.cardIndex] = next;
  const nextLanes = [...lanes];
  nextLanes[location.laneIndex] = { ...location.lane, cards };
  return nextLanes;
}
