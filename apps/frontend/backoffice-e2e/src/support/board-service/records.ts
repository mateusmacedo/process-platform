/** Valor JSON livre, como os campos de transição e os valores dos campos do tipo. */
export type JsonObject = Record<string, unknown>;

export interface WipRecord {
  limit: number;
  strict: boolean;
}

export interface ColumnRecord {
  id: string;
  name: string;
  wip: WipRecord | null;
  hidden: boolean;
  locked: boolean;
  revision: number;
}

export interface CardTypeRecord {
  id: string;
  name: string;
  color: string;
  fields: JsonObject;
  revision: number;
}

export interface LabelRecord {
  id: string;
  name: string;
  color: string;
}

export interface BoardRecord {
  id: string;
  workspaceId: string;
  name: string;
  codePrefix: string;
  rules: string[];
  doneColumnId: string | null;
  labels: LabelRecord[];
  legacyBindings: JsonObject | null;
  revision: number;
  columns: ColumnRecord[];
  cardTypes: CardTypeRecord[];
  nextNumber: number;
}

export interface ChecklistItemRecord {
  id: string;
  text: string;
  done: boolean;
}

export interface ArchivedRecord {
  at: string;
  rootId: string;
}

export interface CardRecord {
  id: string;
  boardId: string;
  columnId: string;
  number: number;
  title: string;
  description: string;
  typeId: string | null;
  fields: JsonObject;
  labelIds: string[];
  dueDate: string | null;
  dueDone: boolean;
  checklist: ChecklistItemRecord[];
  assigneeId: string | null;
  parentId: string | null;
  blockedBy: string[];
  relatedCardIds: string[];
  archived: ArchivedRecord | null;
  legacyProcess: JsonObject | null;
  legacyStepOf: JsonObject | null;
  revision: number;
  /** A ordem do card na coluna; menor vem antes. */
  position: number;
}

export interface CommentRecord {
  id: string;
  cardId: string;
  authorId: string;
  text: string;
  createdAt: string;
}

export interface AttachmentRecord {
  id: string;
  cardId: string;
  name: string;
  kind: 'file' | 'link';
  mediaType: string | null;
  size: number | null;
  url: string | null;
  addedBy: string;
  addedAt: string;
  /** O conteúdo do arquivo, para o download; `null` no link. */
  content: Buffer | null;
}

export interface ActivityRecord {
  eventId: string;
  type: string;
  occurredAt: string;
  actor: string;
  correlationId: string;
  causationId: string | null;
  body: JsonObject;
}
