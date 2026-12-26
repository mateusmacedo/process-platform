import { randomUUID } from 'node:crypto';
import { notFound } from '../service-refusal';
import type { ExecutionPort } from './execution-port';
import type {
  ActivityRecord,
  AttachmentRecord,
  AutomationExecutionRecord,
  AutomationFieldRefusal,
  AutomationRecord,
  BoardRecord,
  CardRecord,
  ColumnRecord,
  CommentRecord,
  JsonObject,
} from './records';
import { replaceById } from './replace-by-id';
import {
  type BoardSeed,
  cardsOfSeed,
  cardTypeOfSeed,
  columnOfSeed,
} from './seeds';

const DEFAULT_CODE_PREFIX = 'QD';

/** A pessoa do workspace, como `GET /access/workspaces/{id}` a devolve: `roles` são os ids dos papéis dela. */
export interface WorkspaceMember {
  readonly personId: string;
  readonly name: string;
  readonly email: string;
  readonly roles: readonly string[];
}

/** Um papel do workspace, como `GET /access/workspaces/{id}` o devolve. */
export interface WorkspaceRole {
  readonly id: string;
  readonly name: string;
  readonly permissions: readonly string[];
}

/** Um agrupamento citado num membro: o tipo (grupo, cargo ou unidade) e o id. */
export interface GroupReference {
  readonly kind: 'group' | 'position' | 'unit';
  readonly id: string;
}

/** Um grupo, cargo ou unidade do workspace, como `GET /access/workspaces/{id}` o devolve, com os `personId` dele. */
export interface WorkspaceGroup extends GroupReference {
  readonly name: string;
  readonly members: readonly string[];
}

export interface RolesOfPerson {
  readonly personId: string;
  /** Os ids dos papéis; a pessoa fica só com estes. */
  readonly roleIds: readonly string[];
}

export interface BoardWorldParams {
  readonly workspaceId: string;
  /** As pessoas do workspace ativo; a primeira é a pessoa logada, que faz os comandos. */
  readonly members: readonly WorkspaceMember[];
}

export interface BoardKey {
  readonly workspaceId: string;
  readonly boardId: string;
}

export interface CardKey {
  readonly workspaceId: string;
  readonly cardId: string;
}

export interface ColumnKey {
  readonly board: BoardRecord;
  readonly columnId: string;
}

/** Um evento do histórico do card: o tipo, como `card.moved.v1`, e o corpo. */
export interface ActivityEntry {
  readonly type: string;
  readonly body?: JsonObject;
  readonly automation?: { readonly id: string; readonly name: string };
  /** Quem fez; sem ele, a pessoa logada no e2e. */
  readonly actor?: string;
}

export interface RecordActivityParams extends ActivityEntry {
  readonly card: CardRecord;
}

export interface CardTitlesParams {
  readonly columnName: string;
  readonly boardId?: string;
}

/**
 * O estado do `board` simulado num teste: quadros, cards, comentários, anexos e histórico, no formato que o serviço
 * guarda. Cada teste começa com o seu, e os specs semeiam e leem por aqui. Os registros não mudam:
 * cada comando grava a versão nova no lugar da anterior.
 */
export class BoardWorld {
  readonly workspaceId: string;
  /** Quem faz os comandos: a pessoa logada no e2e. */
  readonly actor: string;
  private memberList: readonly WorkspaceMember[];
  private roleList: readonly WorkspaceRole[] = [];
  private groupList: readonly WorkspaceGroup[] = [];
  private boardList: readonly BoardRecord[] = [];
  private cardList: readonly CardRecord[] = [];
  private automationList: readonly AutomationRecord[] = [];
  private readonly executionsByAutomation = new Map<
    string,
    readonly AutomationExecutionRecord[]
  >();
  private automationRejection: readonly AutomationFieldRefusal[] | null = null;
  private commentList: readonly CommentRecord[] = [];
  private attachmentList: readonly AttachmentRecord[] = [];
  private readonly activityByCard = new Map<
    string,
    readonly ActivityRecord[]
  >();
  private executionPort: ExecutionPort | null = null;

  constructor({ workspaceId, members }: BoardWorldParams) {
    this.workspaceId = workspaceId;
    this.memberList = [...members];
    this.actor = members[0]?.personId ?? 'person-unknown';
  }

  /**
   * As pessoas do workspace ativo, que o painel lê do `access` para o responsável e os autores, e o `task` simulado
   * para saber quem participa do workspace e com quais papéis.
   */
  get members(): readonly WorkspaceMember[] {
    return this.memberList;
  }

  /** Os papéis do workspace ativo, como o `access` os devolve. */
  get roles(): readonly WorkspaceRole[] {
    return this.roleList;
  }

  /** O diretório do workspace ativo (grupos, cargos e unidades), como o `access` o devolve. */
  get groups(): readonly WorkspaceGroup[] {
    return this.groupList;
  }

  /** Os agrupamentos em que a pessoa está, como o `access` os cita no membro. */
  groupsOf(personId: string): readonly GroupReference[] {
    return this.groupList
      .filter((group) => group.members.includes(personId))
      .map((group) => ({ kind: group.kind, id: group.id }));
  }

  /** As automações guardadas do quadro, na ordem em que entraram. */
  automationsOf(boardId: string): readonly AutomationRecord[] {
    return this.automationList.filter(
      (automation) => automation.boardId === boardId,
    );
  }

  /** Grava a automação, no fim da lista, ou troca no lugar a que tem o mesmo `id`. */
  saveAutomation(automation: AutomationRecord): void {
    const known = this.automationList.some(
      (current) => current.id === automation.id,
    );
    this.automationList = known
      ? this.automationList.map((current) =>
          current.id === automation.id ? automation : current,
        )
      : [...this.automationList, automation];
  }

  /** Tira a automação da lista, se ela estiver lá. */
  removeAutomation(id: string): void {
    this.automationList = this.automationList.filter(
      (automation) => automation.id !== id,
    );
  }

  /**
   * Semeia o histórico de uma automação, na ordem em que a tela deve mostrar (do mais recente ao mais antigo). Cada
   * chamada troca o histórico anterior.
   */
  seedAutomationExecutions(
    automationId: string,
    executions: readonly AutomationExecutionRecord[],
  ): void {
    this.executionsByAutomation.set(automationId, executions);
  }

  /** O histórico semeado de uma automação; vazio quando ela ainda não rodou. */
  automationExecutionsOf(
    automationId: string,
  ): readonly AutomationExecutionRecord[] {
    return this.executionsByAutomation.get(automationId) ?? [];
  }

  /**
   * A próxima gravação de automação (criação ou edição) é recusada com
   * `422 automation_invalid` e estes campos; as seguintes voltam ao normal.
   * A condição CEL não é avaliada aqui, então o teste escolhe o motivo que o
   * `board` daria.
   */
  rejectNextAutomationSave(fields: readonly AutomationFieldRefusal[]): void {
    this.automationRejection = fields;
  }

  /** Entrega a recusa pendente, uma vez: a próxima gravação a consome. */
  takeAutomationRejection(): readonly AutomationFieldRefusal[] | null {
    const fields = this.automationRejection;
    this.automationRejection = null;
    return fields;
  }

  /** Cria o papel do workspace, no fim da lista, ou troca no lugar o que tem o mesmo `id`. */
  defineRole(role: WorkspaceRole): void {
    const saved = { ...role, permissions: [...role.permissions] };
    const known = this.roleList.some((current) => current.id === role.id);
    this.roleList = known
      ? this.roleList.map((current) =>
          current.id === role.id ? saved : current,
        )
      : [...this.roleList, saved];
  }

  /** Cria o agrupamento do workspace, no fim da lista, ou troca no lugar o que tem o mesmo `id`. */
  defineGroup(group: WorkspaceGroup): void {
    const saved = { ...group, members: [...group.members] };
    const known = this.groupList.some((current) => current.id === group.id);
    this.groupList = known
      ? replaceById({ list: this.groupList, next: saved })
      : [...this.groupList, saved];
  }

  /** A pessoa entra no workspace, no fim da lista, ou é trocada no lugar pela de mesmo `personId`. */
  addMember(member: WorkspaceMember): void {
    const saved = { ...member, roles: [...member.roles] };
    const known = this.memberList.some(
      (current) => current.personId === member.personId,
    );
    this.memberList = known
      ? this.memberList.map((current) =>
          current.personId === member.personId ? saved : current,
        )
      : [...this.memberList, saved];
  }

  /**
   * A pessoa do workspace passa a ter só esses papéis; vale na leitura seguinte, como o papel ganho ou perdido no
   * `access`.
   */
  giveRoles({ personId, roleIds }: RolesOfPerson): void {
    const member = this.memberList.find(
      (current) => current.personId === personId,
    );
    if (member === undefined) {
      throw new Error(`A pessoa ${personId} não participa do workspace.`);
    }
    this.addMember({ ...member, roles: [...roleIds] });
  }

  get boards(): readonly BoardRecord[] {
    return this.boardList;
  }

  get cards(): readonly CardRecord[] {
    return this.cardList;
  }

  get comments(): readonly CommentRecord[] {
    return this.commentList;
  }

  get attachments(): readonly AttachmentRecord[] {
    return this.attachmentList;
  }

  /** O histórico do card, o mais recente primeiro. */
  activityOf(cardId: string): readonly ActivityRecord[] {
    return this.activityByCard.get(cardId) ?? [];
  }

  /** Cria o quadro ou troca o que tem o mesmo `id`, com os cards numerados na ordem em que aparecem. */
  seedBoard(seed: BoardSeed): BoardRecord {
    this.dropBoard(seed.id);
    const cards = cardsOfSeed(seed);
    const board: BoardRecord = {
      id: seed.id,
      workspaceId: seed.workspaceId ?? this.workspaceId,
      name: seed.name,
      codePrefix: seed.codePrefix ?? DEFAULT_CODE_PREFIX,
      rules: [...(seed.rules ?? [])],
      doneColumnId: seed.doneColumnId ?? null,
      labels: (seed.labels ?? []).map((label) => ({ ...label })),
      bindings: [],
      revision: 1,
      columns: seed.columns.map(columnOfSeed),
      cardTypes: (seed.cardTypes ?? []).map(cardTypeOfSeed),
      nextNumber: cards.length + 1,
    };
    this.boardList = [...this.boardList, board];
    this.cardList = [...this.cardList, ...cards];
    return board;
  }

  dropBoard(boardId: string): void {
    this.boardList = this.boardList.filter((board) => board.id !== boardId);
    this.cardList = this.cardList.filter((card) => card.boardId !== boardId);
  }

  /** Grava a versão nova do quadro no lugar da que tem o mesmo `id`. */
  saveBoard(board: BoardRecord): BoardRecord {
    this.boardList = replaceById({ list: this.boardList, next: board });
    return board;
  }

  /** O número do próximo card do quadro, já reservado: o seguinte fica para o card depois deste. */
  reserveCardNumber(boardId: string): number {
    const board = this.boardList.find((candidate) => candidate.id === boardId);
    if (board === undefined) {
      throw new Error(`O quadro ${boardId} não existe.`);
    }
    this.saveBoard({ ...board, nextNumber: board.nextNumber + 1 });
    return board.nextNumber;
  }

  addCard(card: CardRecord): CardRecord {
    this.cardList = [...this.cardList, card];
    return card;
  }

  /**
   * Grava a versão nova do card no lugar da que tem o mesmo `id`. Gravar direto, com a tela aberta, é a mudança de
   * outra pessoa: a próxima edição do painel sobre o card recebe o `412`.
   */
  saveCard(card: CardRecord): CardRecord {
    this.cardList = replaceById({ list: this.cardList, next: card });
    return card;
  }

  addComment(comment: CommentRecord): CommentRecord {
    this.commentList = [...this.commentList, comment];
    return comment;
  }

  removeComment(commentId: string): void {
    this.commentList = this.commentList.filter(
      (comment) => comment.id !== commentId,
    );
  }

  addAttachment(attachment: AttachmentRecord): AttachmentRecord {
    this.attachmentList = [...this.attachmentList, attachment];
    return attachment;
  }

  removeAttachment(attachmentId: string): void {
    this.attachmentList = this.attachmentList.filter(
      (attachment) => attachment.id !== attachmentId,
    );
  }

  board({ workspaceId, boardId }: BoardKey): BoardRecord {
    const found = this.boardList.find(
      (board) => board.id === boardId && board.workspaceId === workspaceId,
    );
    if (found === undefined) {
      throw notFound('Quadro não encontrado.');
    }
    return found;
  }

  boardOf(card: CardRecord): BoardRecord {
    const found = this.boardList.find((board) => board.id === card.boardId);
    if (found === undefined) {
      throw new Error(
        `O card ${card.id} aponta para um quadro que não existe.`,
      );
    }
    return found;
  }

  card({ workspaceId, cardId }: CardKey): CardRecord {
    const found = this.cardList.find((card) => card.id === cardId);
    if (
      found === undefined ||
      this.boardOf(found).workspaceId !== workspaceId
    ) {
      throw notFound('Card não encontrado.');
    }
    return found;
  }

  column({ board, columnId }: ColumnKey): ColumnRecord {
    const found = board.columns.find((column) => column.id === columnId);
    if (found === undefined) {
      throw notFound('Coluna não encontrada.');
    }
    return found;
  }

  /** Os cards vivos da coluna, na ordem da tela. */
  columnCards({ board, columnId }: ColumnKey): CardRecord[] {
    const inColumn = this.cardList.filter(
      (card) =>
        card.boardId === board.id &&
        card.columnId === columnId &&
        card.archived === null,
    );
    return inColumn.sort((left, right) => left.position - right.position);
  }

  childrenOf(cardId: string): CardRecord[] {
    return this.cardList.filter((card) => card.parentId === cardId);
  }

  /** O card e todos os descendentes, o card primeiro. */
  treeOf(card: CardRecord): CardRecord[] {
    const tree: CardRecord[] = [card];
    for (const child of this.childrenOf(card.id)) {
      tree.push(...this.treeOf(child));
    }
    return tree;
  }

  recordActivity({
    card,
    type,
    body = {},
    automation,
    actor = this.actor,
  }: RecordActivityParams): void {
    const entry: ActivityRecord = {
      eventId: randomUUID(),
      type,
      occurredAt: new Date().toISOString(),
      actor,
      correlationId: randomUUID(),
      causationId: null,
      body,
      ...(automation === undefined ? {} : { automation }),
    };
    this.activityByCard.set(card.id, [entry, ...this.activityOf(card.id)]);
  }

  /** Os títulos dos cards vivos de uma coluna, como o serviço guardou; sem `boardId`, o primeiro quadro. */
  cardTitles({ columnName, boardId }: CardTitlesParams): string[] {
    const board =
      boardId === undefined
        ? this.boardList[0]
        : this.board({ workspaceId: this.workspaceId, boardId });
    const column = board?.columns.find(
      (candidate) => candidate.name === columnName,
    );
    if (board === undefined || column === undefined) {
      return [];
    }
    return this.columnCards({ board, columnId: column.id }).map(
      (card) => card.title,
    );
  }

  /** O card pelo título exato, em qualquer quadro; `undefined` sem ele. */
  cardByTitle(title: string): CardRecord | undefined {
    return this.cardList.find((card) => card.title === title);
  }

  /** Liga o quadro ao `run` e ao `task` simulados, que o `board` aciona na reserva, na delegação e na conclusão. */
  connectExecution(port: ExecutionPort): void {
    this.executionPort = port;
  }

  get execution(): ExecutionPort {
    if (this.executionPort === null) {
      throw new Error('O board simulado não está ligado ao run e ao task.');
    }
    return this.executionPort;
  }
}
