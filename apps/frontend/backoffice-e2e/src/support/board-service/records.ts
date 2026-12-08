/** Valor JSON livre, como os campos de transição e os valores dos campos do tipo. */
export type JsonObject = Readonly<Record<string, unknown>>;

export interface WipRecord {
  readonly limit: number;
  readonly strict: boolean;
}

export interface ColumnRecord {
  readonly id: string;
  readonly name: string;
  readonly wip: WipRecord | null;
  readonly hidden: boolean;
  readonly locked: boolean;
  readonly revision: number;
}

export interface CardTypeRecord {
  readonly id: string;
  readonly name: string;
  readonly color: string;
  readonly fields: JsonObject;
  readonly revision: number;
}

export interface LabelRecord {
  readonly id: string;
  readonly name: string;
  readonly color: string;
}

export interface BoardRecord {
  readonly id: string;
  readonly workspaceId: string;
  readonly name: string;
  readonly codePrefix: string;
  readonly rules: readonly string[];
  readonly doneColumnId: string | null;
  readonly labels: readonly LabelRecord[];
  readonly legacyBindings: JsonObject | null;
  readonly revision: number;
  readonly columns: readonly ColumnRecord[];
  readonly cardTypes: readonly CardTypeRecord[];
  readonly nextNumber: number;
}

export interface ChecklistItemRecord {
  readonly id: string;
  readonly text: string;
  readonly done: boolean;
}

export interface ArchivedRecord {
  readonly at: string;
  readonly rootId: string;
}

export interface CardRecord {
  readonly id: string;
  readonly boardId: string;
  readonly columnId: string;
  readonly number: number;
  readonly title: string;
  readonly description: string;
  readonly typeId: string | null;
  readonly fields: JsonObject;
  readonly labelIds: readonly string[];
  readonly dueDate: string | null;
  readonly dueDone: boolean;
  readonly checklist: readonly ChecklistItemRecord[];
  readonly assigneeId: string | null;
  readonly parentId: string | null;
  readonly blockedBy: readonly string[];
  readonly relatedCardIds: readonly string[];
  readonly archived: ArchivedRecord | null;
  readonly legacyProcess: JsonObject | null;
  readonly legacyStepOf: JsonObject | null;
  readonly revision: number;
  /** A ordem do card na coluna; menor vem antes. */
  readonly position: number;
}

export interface CommentRecord {
  readonly id: string;
  readonly cardId: string;
  readonly authorId: string;
  readonly text: string;
  readonly createdAt: string;
}

export interface AttachmentRecord {
  readonly id: string;
  readonly cardId: string;
  readonly name: string;
  readonly kind: 'file' | 'link';
  readonly mediaType: string | null;
  readonly size: number | null;
  readonly url: string | null;
  readonly addedBy: string;
  readonly addedAt: string;
  /** O conteúdo do arquivo, para o download; `null` no link. */
  readonly content: Buffer | null;
}

export interface ActivityRecord {
  readonly eventId: string;
  readonly type: string;
  readonly occurredAt: string;
  readonly actor: string;
  readonly correlationId: string;
  readonly causationId: string | null;
  readonly body: JsonObject;
}
