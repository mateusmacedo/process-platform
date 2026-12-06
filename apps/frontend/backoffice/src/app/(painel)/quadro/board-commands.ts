import type { ProblemField } from '@/shared/api/problem';
import type { RunAction } from '@/shared/process/engine';

import type {
  BoardCardType,
  BoardLabel,
  BoardLane,
  BoardProcess,
  BoardRules,
  BoardStartBinding,
  CardAttachment,
  CardFieldDefinition,
  CardFieldValue,
  CardRelation,
} from './model/board';
import type { CardPatch } from './model/cards';
import type { RelationTarget } from './model/relations';

export interface SetLanesChange {
  readonly lanes: readonly BoardLane[];
}

export interface RenameLaneChange {
  readonly laneId: string;
  readonly title: string;
}

export interface RemoveLaneChange {
  readonly laneId: string;
  readonly moveCardsTo?: string;
}

export interface SetWipLimitChange {
  readonly laneId: string;
  readonly limit: number | undefined;
  /** O limite bloqueia a entrada manual de cards na coluna cheia. */
  readonly strict?: boolean;
}

export interface SetLaneHiddenChange {
  readonly laneId: string;
  readonly hidden: boolean;
}

export interface SetLaneLockedChange {
  readonly laneId: string;
  readonly locked: boolean;
}

export interface AddCardInput {
  readonly laneId: string;
  readonly title: string;
  readonly parentId?: string;
}

export interface UpdateCardChange {
  readonly cardId: string;
  readonly patch: CardPatch;
}

export interface MoveCardToLaneChange {
  readonly cardId: string;
  readonly laneId: string;
}

export interface SetParentChange {
  readonly cardId: string;
  readonly parentId: string | undefined;
}

export interface SetAssigneeChange {
  readonly cardId: string;
  readonly assigneeId: string | undefined;
}

export interface SetDueDateChange {
  readonly cardId: string;
  readonly dueDate: string | undefined;
}

export interface SetDueDoneChange {
  readonly cardId: string;
  readonly done: boolean;
}

export interface AddChecklistItemChange {
  readonly cardId: string;
  readonly text: string;
}

export interface ChecklistItemChange {
  readonly cardId: string;
  readonly itemId: string;
}

export interface AddCommentChange {
  readonly cardId: string;
  readonly text: string;
}

export interface RemoveCommentChange {
  readonly cardId: string;
  readonly commentId: string;
}

export interface AddAttachmentChange {
  readonly cardId: string;
  readonly attachment: Omit<CardAttachment, 'id' | 'at'>;
}

export interface RemoveAttachmentChange {
  readonly cardId: string;
  readonly attachmentId: string;
}

export interface ToggleLabelChange {
  readonly cardId: string;
  readonly labelId: string;
}

export interface CreateLabelInput {
  readonly name: string;
  readonly color: BoardLabel['color'];
  /** Card que já recebe a etiqueta criada. */
  readonly cardId?: string;
}

export interface UpdateLabelChange {
  readonly labelId: string;
  readonly patch: Partial<Pick<BoardLabel, 'name' | 'color'>>;
}

export interface SetCardTypeChange {
  readonly cardId: string;
  /** Tipo do catálogo; `undefined` volta o card ao tipo padrão. */
  readonly typeId: string | undefined;
}

/** Valores dos campos do tipo do card, pelo nome do campo; `null` tira o valor. */
export interface SetCardFieldsChange {
  readonly cardId: string;
  readonly fields: Readonly<Record<string, CardFieldValue | null>>;
}

export interface CreateCardTypeInput {
  readonly name: string;
  readonly color: BoardCardType['color'];
}

export interface UpdateCardTypeChange {
  readonly typeId: string;
  readonly patch: Partial<Pick<BoardCardType, 'name' | 'color'>>;
}

/** Todos os campos do tipo, na ordem da tela: o campo que não vier sai do tipo. */
export interface DefineCardTypeFieldsChange {
  readonly typeId: string;
  readonly fields: readonly CardFieldDefinition[];
}

/** A recusa dos campos do tipo: a frase para a tela e cada ponto recusado, pelo caminho no esquema. */
export interface CardTypeFieldsRefusal {
  readonly message: string;
  readonly fields: readonly ProblemField[];
}

export interface ConfigureSettings {
  /** Prefixo do código dos cards; inválido não muda nada. */
  readonly keyPrefix?: string;
  /** Coluna que conta como concluída; `null` tira. */
  readonly doneLaneId?: string | null;
  /** O conjunto inteiro das regras do quadro: a que não vier ligada fica desligada. */
  readonly rules?: BoardRules;
  /** O conjunto inteiro dos inícios automáticos de processo. */
  readonly startBindings?: readonly BoardStartBinding[];
}

export interface StartProcessChange {
  readonly cardId: string;
  /** Versão publicada que o card vai seguir, com o roteiro dela. */
  readonly process: BoardProcess;
  /** Quem iniciou, para a trilha da execução. */
  readonly by?: string;
}

export interface AdvanceProcessChange {
  readonly cardId: string;
  readonly action: RunAction;
  /** Quem agiu, para a trilha da execução. */
  readonly by?: string;
}

export interface DelegateStepChange {
  /** Card dono do processo. */
  readonly cardId: string;
  /** Ficha parada na etapa que o card filho vai executar. */
  readonly tokenId: string;
  /** Quem entregou a etapa, para a trilha da execução. */
  readonly by?: string;
}

export interface BlockerChange {
  /** Card bloqueado. */
  readonly cardId: string;
  /** Card que bloqueia. */
  readonly blockerId: string;
}

export interface AddRelationChange {
  readonly cardId: string;
  readonly relation: CardRelation;
}

export interface RemoveRelationChange {
  readonly cardId: string;
  readonly target: RelationTarget;
}

/**
 * O que as telas do quadro pedem; cada comando vira um registro no histórico do card. O que espera a resposta de quem
 * guarda o quadro devolve uma `Promise`; a recusa chega à tela pelo aviso do quadro, com o motivo em uma frase.
 */
export interface BoardCommands {
  /** Aplica a configuração do quadro; cada parte mudada é um pedido, e a parte recusada é avisada. */
  readonly configure: (settings: ConfigureSettings) => void;

  /**
   * Troca as colunas de uma vez, depois de um arraste ou de um passo pelo teclado. `false` quando a troca foi recusada
   * na hora: nada mudou, e a tela já mostra o motivo. A recusa que vem depois desfaz a troca e chega pelo aviso.
   */
  readonly setLanes: (change: SetLanesChange) => boolean;
  /** Devolve o id da coluna criada, ou `undefined` quando o nome veio vazio ou a criação foi recusada. */
  readonly addLane: (title: string) => Promise<string | undefined>;
  readonly renameLane: (change: RenameLaneChange) => void;
  readonly removeLane: (change: RemoveLaneChange) => void;
  readonly setWipLimit: (change: SetWipLimitChange) => void;
  /** Oculta ou mostra a coluna; a última visível não sai da tela. */
  readonly setLaneHidden: (change: SetLaneHiddenChange) => void;
  readonly showAllLanes: () => void;
  readonly setLaneLocked: (change: SetLaneLockedChange) => void;
  readonly setArchiveLaneHidden: (hidden: boolean) => void;

  /** Devolve o id do card criado, ou `undefined` quando o título veio vazio ou a criação foi recusada. */
  readonly addCard: (card: AddCardInput) => Promise<string | undefined>;
  readonly updateCard: (change: UpdateCardChange) => void;
  readonly moveCardToLane: (change: MoveCardToLaneChange) => void;
  readonly setParent: (change: SetParentChange) => void;
  /** Devolve o id da cópia, ou `undefined` quando a cópia foi recusada. */
  readonly duplicateCard: (cardId: string) => Promise<string | undefined>;

  readonly setAssignee: (change: SetAssigneeChange) => void;
  readonly setDueDate: (change: SetDueDateChange) => void;
  readonly setDueDone: (change: SetDueDoneChange) => void;
  readonly addChecklistItem: (change: AddChecklistItemChange) => void;
  readonly toggleChecklistItem: (change: ChecklistItemChange) => void;
  readonly removeChecklistItem: (change: ChecklistItemChange) => void;
  readonly addComment: (change: AddCommentChange) => void;
  readonly removeComment: (change: RemoveCommentChange) => void;
  readonly addAttachment: (change: AddAttachmentChange) => void;
  readonly removeAttachment: (change: RemoveAttachmentChange) => void;

  readonly toggleLabel: (change: ToggleLabelChange) => void;
  /** Devolve o id da etiqueta criada, ou `undefined` quando o nome veio vazio ou repetido, ou foi recusado. */
  readonly createLabel: (
    label: CreateLabelInput,
  ) => Promise<string | undefined>;
  readonly updateLabel: (change: UpdateLabelChange) => void;
  readonly removeLabel: (labelId: string) => void;

  readonly setCardType: (change: SetCardTypeChange) => void;
  /** Devolve os campos recusados, com o motivo; vazio quando gravou ou quando a recusa foi outra, dita no aviso. */
  readonly setCardFields: (
    change: SetCardFieldsChange,
  ) => Promise<readonly ProblemField[]>;
  /** Devolve o id do tipo criado, ou `undefined` quando o nome veio vazio ou repetido, ou foi recusado. */
  readonly createCardType: (
    input: CreateCardTypeInput,
  ) => Promise<string | undefined>;
  readonly updateCardType: (change: UpdateCardTypeChange) => void;
  /** Grava os campos do tipo. Devolve a recusa, ou `undefined` quando gravou. */
  readonly defineCardTypeFields: (
    change: DefineCardTypeFieldsChange,
  ) => Promise<CardTypeFieldsRefusal | undefined>;
  /** Exclui o tipo que nenhum card usa; o tipo em uso continua no catálogo. */
  readonly removeCardType: (typeId: string) => void;

  readonly archiveCard: (cardId: string) => void;
  readonly restoreArchived: (entryId: string) => void;

  /** Inicia o processo no card. Devolve o motivo da recusa, ou `undefined` quando iniciou. */
  readonly startProcess: (
    change: StartProcessChange,
  ) => Promise<string | undefined>;
  /** Age numa etapa do processo do card. Devolve o motivo da recusa, ou `undefined` quando aplicou. */
  readonly advanceProcess: (
    change: AdvanceProcessChange,
  ) => Promise<string | undefined>;
  /** Tira do card a execução concluída ou cancelada; o histórico do card fica. */
  readonly removeProcess: (cardId: string) => void;
  /** Entrega a etapa a um card filho novo. Devolve o id dele, ou `undefined` quando o quadro recusou e avisou. */
  readonly delegateStep: (
    change: DelegateStepChange,
  ) => Promise<string | undefined>;
  /**
   * Age, a partir do card filho, na etapa que ele executa; `cardId` é o do filho. A etapa resolvida leva o filho para
   * a coluna de conclusão. Devolve o motivo da recusa, ou `undefined` quando aplicou.
   */
  readonly resolveDelegatedStep: (
    change: AdvanceProcessChange,
  ) => Promise<string | undefined>;

  /**
   * Faz um card bloquear outro. Devolve o motivo da recusa (o próprio card, card fora das colunas, ciclo de
   * dependência), ou `undefined` quando aplicou.
   */
  readonly addBlocker: (change: BlockerChange) => Promise<string | undefined>;
  readonly removeBlocker: (change: BlockerChange) => void;
  /** Relaciona o card a um card de outro quadro do mesmo espaço; as duas pontas são gravadas juntas. */
  readonly addRelation: (change: AddRelationChange) => void;
  readonly removeRelation: (change: RemoveRelationChange) => void;
  /** O item do checklist vira card filho. Devolve o id dele, ou `undefined` quando o quadro recusou e avisou. */
  readonly convertChecklistItem: (
    change: ChecklistItemChange,
  ) => Promise<string | undefined>;
  /** Duplica o card com todas as descendentes. Devolve o id da cópia, ou `undefined` quando o quadro recusou e avisou. */
  readonly duplicateCardTree: (cardId: string) => Promise<string | undefined>;
}
