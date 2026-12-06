import type { ProcessPlan } from '@/shared/process/plan';
import type { ProcessRun } from '@/shared/process/run';

import type { LinkActivity } from './link-activity';

/** Item do checklist de um card; o id só precisa ser único dentro do card. */
export interface ChecklistItem {
  readonly id: string;
  readonly text: string;
  readonly done: boolean;
}

/** Registro do processo do card no histórico dele. */
export type ProcessActivity =
  | {
      readonly at: string;
      readonly kind: 'process-started';
      readonly name: string;
    }
  | {
      readonly at: string;
      readonly kind: 'process-step';
      readonly step: string;
      /** Ramo escolhido, desfecho da aprovação, exceção ou observação do motor. */
      readonly detail?: string;
    }
  | {
      readonly at: string;
      readonly kind: 'process-finished';
      readonly name: string;
      readonly outcome?: string;
    }
  | {
      readonly at: string;
      readonly kind: 'process-cancelled';
      readonly name: string;
    }
  | {
      readonly at: string;
      readonly kind: 'process-removed';
      readonly name: string;
    };

/** Registro do histórico do card, com o que mudou na hora em que mudou (`at`, ISO 8601). */
export type CardActivity =
  | ProcessActivity
  | LinkActivity
  | { readonly at: string; readonly kind: 'created'; readonly lane: string }
  | {
      readonly at: string;
      readonly kind: 'moved';
      readonly from: string;
      readonly to: string;
    }
  | {
      readonly at: string;
      readonly kind: 'renamed';
      readonly from: string;
      readonly to: string;
    }
  | { readonly at: string; readonly kind: 'description' }
  | {
      readonly at: string;
      readonly kind: 'parent';
      readonly from?: string;
      readonly to?: string;
    }
  | {
      readonly at: string;
      readonly kind: 'labels';
      readonly added: readonly string[];
      readonly removed: readonly string[];
    }
  | { readonly at: string; readonly kind: 'due'; readonly to?: string }
  | { readonly at: string; readonly kind: 'due-done'; readonly done: boolean }
  | {
      readonly at: string;
      readonly kind: 'checklist';
      readonly done: number;
      readonly total: number;
    }
  | { readonly at: string; readonly kind: 'archived' }
  | { readonly at: string; readonly kind: 'restored'; readonly lane: string }
  | { readonly at: string; readonly kind: 'duplicated'; readonly from: string }
  | { readonly at: string; readonly kind: 'assignee'; readonly to?: string }
  | { readonly at: string; readonly kind: 'type'; readonly to: string }
  | {
      readonly at: string;
      readonly kind: 'wip-exceeded';
      readonly lane: string;
    }
  | {
      readonly at: string;
      readonly kind: 'attachment';
      readonly added?: string;
      readonly removed?: string;
    };

/** Pessoa que pode ser responsável pelos cards do quadro. */
export interface BoardPerson {
  readonly id: string;
  readonly name: string;
}

/** Comentário do card; o id só precisa ser único dentro do card. */
export interface CardComment {
  readonly id: string;
  /** Data e hora, ISO 8601. */
  readonly at: string;
  readonly author: string;
  readonly text: string;
  /** Id interno de quem escreveu, que é quem pode remover; só o comentário lido do serviço tem. */
  readonly authorId?: string;
}

/** Anexo do card: um link, ou um arquivo pequeno guardado como `data:` URL. */
export interface CardAttachment {
  readonly id: string;
  readonly name: string;
  readonly url: string;
  /** Data e hora, ISO 8601. */
  readonly at: string;
  /** Tamanho do arquivo, em bytes; link não tem. */
  readonly size?: number;
}

/** Etapa do processo de outro card que este card executa. */
export interface CardStepLink {
  readonly cardId: string;
  /** Ficha parada na etapa; a ligação só vale enquanto a ficha existe. */
  readonly tokenId: string;
}

/** Card de outro quadro, gravado nos dois cards; código, título e quadro são cópias, para mostrar sem ler o outro. */
export interface CardRelation {
  readonly boardId: string;
  readonly boardName: string;
  readonly cardId: string;
  readonly key: string;
  readonly title: string;
}

/** Valor de um campo do tipo do card: texto (também a data `AAAA-MM-DD` e a opção da lista), número ou sim e não. */
export type CardFieldValue = string | number | boolean;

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
  /** Execução do processo deste card; o roteiro dela fica em `Board.processes`. */
  readonly process?: ProcessRun;
  readonly blockedBy?: readonly string[];
  readonly stepOf?: CardStepLink;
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
   * Com o limite, a coluna cheia recusa a entrada de card movido por pessoa. Regras do quadro e processo continuam
   * movendo, e o histórico do card registra a entrada acima do limite.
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

/** Tipo do valor de um campo; a data e a lista de opções são campos de texto. */
export type CardFieldType = 'string' | 'number' | 'boolean';

/** Campo de um tipo de card, como "Valor" ou "Nota fiscal". */
export interface CardFieldDefinition {
  /** Nome do campo nos valores do card: começa por letra e tem só letras, números e `_`. */
  readonly name: string;
  /** Rótulo na tela. */
  readonly title: string;
  readonly type: CardFieldType;
  /** O texto é uma data `AAAA-MM-DD`. */
  readonly date?: boolean;
  /** Lista de opções; o valor precisa ser uma delas. */
  readonly options?: readonly CardFieldValue[];
  /** Valor inicial que a tela mostra; o serviço não o grava sozinho. */
  readonly defaultValue?: CardFieldValue;
  readonly required: boolean;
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

/** Roteiro congelado de uma versão de processo, guardado uma vez por quadro para os cards que a executam. */
export interface BoardProcess {
  readonly definitionId: string;
  readonly version: number;
  readonly name: string;
  readonly plan: ProcessPlan;
}

/** Coluna para onde um marco do processo leva o card. */
export interface BoardMilestoneLane {
  /** Nome do marco, como está na etapa do roteiro. */
  readonly milestone: string;
  readonly laneId: string;
}

/**
 * Início automático: o card do tipo que uma pessoa põe na coluna, e que não tem processo em andamento, começa a
 * seguir a versão guardada aqui.
 */
export interface BoardStartBinding {
  readonly id: string;
  /** Coluna cuja entrada inicia o processo; nunca a de conclusão. */
  readonly laneId: string;
  /** Tipo de card: o id do catálogo, ou vazio para o tipo padrão. Ausente, vale para qualquer tipo. */
  readonly typeKey?: string;
  /** Versão publicada que o card passa a seguir, com o roteiro dela congelado. */
  readonly process: BoardProcess;
  /** Marcos dessa versão que movem o card; o marco que não está aqui não move. */
  readonly milestones?: readonly BoardMilestoneLane[];
  /** Colunas protegidas: o card do tipo do vínculo só entra nelas levado pelo processo ou por regra do quadro. */
  readonly guardedLaneIds?: readonly string[];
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
  /** Inícios automáticos de processo, um por coluna e tipo de card. */
  readonly startBindings?: readonly BoardStartBinding[];
}

/** O quadro inteiro: colunas, arquivados, etiquetas, configuração e o próximo número de card, que nunca volta atrás. */
export interface Board {
  readonly lanes: readonly BoardLane[];
  /** Do arquivamento mais recente para o mais antigo. */
  readonly archive: readonly ArchiveEntry[];
  readonly labels: readonly BoardLabel[];
  readonly nextNumber: number;
  readonly config: BoardConfig;
  /** Roteiros das execuções dos cards, um por versão de processo; o que nenhum card usa sai do quadro. */
  readonly processes?: readonly BoardProcess[];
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
