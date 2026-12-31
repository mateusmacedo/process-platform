import {
  isCount,
  isFilledText,
  isRecord,
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import { listOf } from './access-contract';
import type { LabelData } from './board-contract';
import { type ItemsReading, toLabel } from './board-contract-readers';

/** Comentário do cartão, sem edição; só quem escreveu o remove. */
export interface CommentData {
  readonly id: string;
  readonly cardId: string;
  /** ID interno da pessoa que escreveu. */
  readonly authorId: string;
  readonly text: string;
  readonly createdAt: string;
  /** A revisão que a exclusão leva no `If-Match`. */
  readonly revision?: number;
}

export type AttachmentKind = 'file' | 'link';

/** Anexo do cartão: um arquivo guardado pelo serviço, baixado pela rota dele, ou um link. */
export interface AttachmentData {
  readonly id: string;
  readonly cardId: string;
  readonly name: string;
  readonly kind: AttachmentKind;
  /** Tipo de mídia declarado no envio; `null` no link. */
  readonly mediaType: string | null;
  /** Tamanho do arquivo, em bytes; `null` no link. */
  readonly size: number | null;
  /** Endereço do link; `null` no arquivo. */
  readonly url: string | null;
  /** ID interno de quem anexou. */
  readonly addedBy: string;
  readonly addedAt: string;
}

/** A outra ponta de uma relação, como está agora. */
export interface RelationData {
  readonly cardId: string;
  readonly code: string;
  readonly title: string;
  readonly boardId: string;
  readonly boardName: string;
  readonly archived: boolean;
}

/** Um registro do histórico do cartão: o fato, quem agiu e o corpo do fato como o serviço gravou, com ids. */
export interface ActivityEntryData {
  readonly eventId: string;
  /** Tipo do fato, como `card.moved.v1`. */
  readonly type: string;
  readonly occurredAt: string;
  /** ID interno da pessoa, ou `system` quando quem agiu foi uma regra do quadro. */
  readonly actor: string;
  readonly correlationId: string;
  readonly causationId: string | null;
  readonly body: UnknownRecord;
  /** A automação que fez o efeito; ausente quando foi uma pessoa. */
  readonly automation?: ActivityAutomationData;
}
/** A automação de origem de um efeito do histórico. */
export interface ActivityAutomationData {
  readonly id: string;
  readonly name: string;
}

/** A etiqueta com a revisão nova do quadro, que muda junto com o catálogo dele. */
export interface RevisedLabelData extends LabelData {
  readonly revision: number;
}

function text(value: unknown): string {
  return optionalText(value) ?? '';
}

function countOrNull(value: unknown): number | null {
  return isCount(value) ? value : null;
}

export function toComment(value: unknown): CommentData | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    cardId: text(value.cardId),
    authorId: text(value.authorId),
    text: text(value.text),
    createdAt: text(value.createdAt),
    ...(isCount(value.revision) ? { revision: value.revision } : {}),
  };
}

export function toAttachment(value: unknown): AttachmentData | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    cardId: text(value.cardId),
    name: text(value.name),
    kind: value.kind === 'link' ? 'link' : 'file',
    mediaType: optionalText(value.mediaType) ?? null,
    size: countOrNull(value.size),
    url: optionalText(value.url) ?? null,
    addedBy: text(value.addedBy),
    addedAt: text(value.addedAt),
  };
}

function toRelation(value: unknown): RelationData | null {
  if (!isRecord(value) || !isFilledText(value.cardId)) {
    return null;
  }
  return {
    cardId: value.cardId,
    code: text(value.code),
    title: text(value.title),
    boardId: text(value.boardId),
    boardName: text(value.boardName),
    archived: value.archived === true,
  };
}

export function toActivityEntry(value: unknown): ActivityEntryData | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.eventId) ||
    !isFilledText(value.type)
  ) {
    return null;
  }
  const automation =
    value.automation === undefined
      ? undefined
      : toActivityAutomation(value.automation);
  if (automation === null) {
    return null;
  }
  return {
    eventId: value.eventId,
    type: value.type,
    occurredAt: text(value.occurredAt),
    actor: text(value.actor),
    correlationId: text(value.correlationId),
    causationId: optionalText(value.causationId) ?? null,
    body: isRecord(value.body) ? value.body : {},
    ...(automation === undefined ? {} : { automation }),
  };
}

/** A automação de origem, quando ela vem; `null` quando vem malformada, porque o registro inteiro então não é lido. */
function toActivityAutomation(value: unknown): ActivityAutomationData | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.id) ||
    !isFilledText(value.name)
  ) {
    return null;
  }
  return { id: value.id, name: value.name };
}

export function toRevisedLabel(value: unknown): RevisedLabelData | null {
  const label = toLabel(value);
  if (label === null || !isRecord(value) || !isCount(value.revision)) {
    return null;
  }
  return { ...label, revision: value.revision };
}

/** Lê a lista sem página (`items`); `null` quando algum item não é lido. */
export function toItems<T>({
  value,
  read,
}: ItemsReading<T>): readonly T[] | null {
  if (!isRecord(value)) {
    return null;
  }
  return listOf(value.items ?? [], read);
}

export function toRelations(value: unknown): readonly RelationData[] | null {
  return toItems({ value, read: toRelation });
}

export function toAttachments(
  value: unknown,
): readonly AttachmentData[] | null {
  return toItems({ value, read: toAttachment });
}
