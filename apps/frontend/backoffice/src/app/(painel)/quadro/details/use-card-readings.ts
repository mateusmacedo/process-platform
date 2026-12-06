import { useMemo } from 'react';

import { useOptionalSession } from '@/core/session/session-context';

import { useBoardReadings } from '../board-readings-context';
import { activityText } from '../model/activity-text';
import { isStoredFile } from '../model/attachments';
import type {
  Board,
  BoardCard,
  BoardPerson,
  CardActivity,
  CardAttachment,
  CardComment,
  CardRelation,
} from '../model/board';
import type { ReadMoreState } from '../read-more';
import type {
  ActivityLine,
  CardAttachmentView,
  CardRelationView,
} from '../store/board-store';
import { type PageReader, singlePage, useReadPages } from '../use-read-pages';
import type { AttachmentItem } from './attachment-list';
import { saveFile } from './save-file';

export interface CardCommentsView {
  readonly comments: readonly CardComment[];
  /** No serviço, só quem escreveu remove o comentário; no navegador, todos. */
  readonly canRemove: (comment: CardComment) => boolean;
  /** Só no quadro do serviço, que lê aos poucos. */
  readonly pages?: ReadMoreState;
}

export interface CardAttachmentsView {
  readonly attachments: readonly AttachmentItem[];
  readonly count: number;
  /** Só no serviço: baixa o arquivo e devolve o motivo da falha, se houver. */
  readonly download?: (attachmentId: string) => Promise<string | undefined>;
  readonly pages?: ReadMoreState;
}

/** Um registro do histórico em uma frase; quem agiu só vem do serviço. */
export interface ActivityLineView {
  readonly id: string;
  readonly at: string;
  readonly text: string;
  readonly actor?: string;
}

export interface CardActivityView {
  /** Do mais recente ao mais antigo. */
  readonly lines: readonly ActivityLineView[];
  readonly pages?: ReadMoreState;
}

/** A outra ponta de uma relação; só a lida do serviço diz se foi arquivada. */
export type RelationView = CardRelation & { readonly archived?: boolean };

export interface CardRelationsView {
  readonly relations: readonly RelationView[];
  readonly pages?: ReadMoreState;
}

const NO_PAGES = 0;

function attachmentOfDocument(attachment: CardAttachment): AttachmentItem {
  return {
    id: attachment.id,
    name: attachment.name,
    kind: isStoredFile(attachment) ? 'file' : 'link',
    url: attachment.url,
    size: attachment.size,
  };
}

function attachmentOfService(attachment: CardAttachmentView): AttachmentItem {
  return {
    id: attachment.id,
    name: attachment.name,
    kind: attachment.kind,
    url: attachment.url,
    size: attachment.size,
  };
}

/** O histórico gravado no documento vem do mais antigo ao mais recente; a tela mostra o contrário. */
function linesOfDocument(
  activity: readonly CardActivity[],
): ActivityLineView[] {
  const lines: ActivityLineView[] = [];
  for (let index = activity.length - 1; index >= 0; index -= 1) {
    const entry = activity[index];
    lines.push({
      id: `${entry.at}-${index}`,
      at: entry.at,
      text: activityText(entry),
    });
  }
  return lines;
}

function lineOfService(line: ActivityLine): ActivityLineView {
  return { id: line.id, at: line.at, text: line.text, actor: line.actor };
}

/** Os comentários do card: os do documento ou os do serviço, lidos aos poucos e relidos depois de comentar. */
export function useCardComments(card: BoardCard): CardCommentsView {
  const scope = useBoardReadings();
  const personId = useOptionalSession()?.user?.personId;
  const readings = scope?.readings;
  const cardId = card.id;
  const read = useMemo<PageReader<CardComment> | null>(
    () => (readings ? (cursor) => readings.comments({ cardId, cursor }) : null),
    [readings, cardId],
  );
  const pages = useReadPages({
    read,
    subject: cardId,
    version: scope?.versions.comments ?? NO_PAGES,
  });
  if (!scope) {
    return { comments: card.comments ?? [], canRemove: () => true };
  }
  return {
    comments: pages.items,
    canRemove: (comment) =>
      personId !== undefined && comment.authorId === personId,
    pages,
  };
}

/** Os anexos do card: os do documento, com o arquivo junto, ou os do serviço, com o arquivo baixado à parte. */
export function useCardAttachments(card: BoardCard): CardAttachmentsView {
  const scope = useBoardReadings();
  const readings = scope?.readings;
  const cardId = card.id;
  const read = useMemo<PageReader<CardAttachmentView> | null>(
    () =>
      readings ? () => readings.attachments(cardId).then(singlePage) : null,
    [readings, cardId],
  );
  const pages = useReadPages({
    read,
    subject: cardId,
    version: scope?.versions.attachments ?? NO_PAGES,
  });
  if (!readings) {
    const attachments = (card.attachments ?? []).map(attachmentOfDocument);
    return { attachments, count: attachments.length };
  }
  const attachments = pages.items.map(attachmentOfService);
  return {
    attachments,
    count: card.attachmentCount ?? attachments.length,
    download: async (attachmentId) => {
      const file = await readings.download({ cardId, attachmentId });
      if (!file.ok) {
        return file.message;
      }
      saveFile(file.value);
      return undefined;
    },
    pages,
  };
}

/** O histórico do card, do mais recente ao mais antigo; o do serviço vem aos poucos, na ordem que ele dá. */
export function useCardActivity(card: BoardCard): CardActivityView {
  const scope = useBoardReadings();
  const readings = scope?.readings;
  const cardId = card.id;
  const read = useMemo<PageReader<ActivityLine> | null>(
    () => (readings ? (cursor) => readings.activity({ cardId, cursor }) : null),
    [readings, cardId],
  );
  const pages = useReadPages({
    read,
    subject: cardId,
    version: scope?.versions.activity ?? NO_PAGES,
  });
  if (!scope) {
    return { lines: linesOfDocument(card.activity ?? []) };
  }
  return { lines: pages.items.map(lineOfService), pages };
}

/** As relações do card com cards de outros quadros, com as duas pontas como estão agora. */
export function useCardRelations(card: BoardCard): CardRelationsView {
  const scope = useBoardReadings();
  const readings = scope?.readings;
  const cardId = card.id;
  const read = useMemo<PageReader<CardRelationView> | null>(
    () => (readings ? () => readings.relations(cardId).then(singlePage) : null),
    [readings, cardId],
  );
  const pages = useReadPages({
    read,
    subject: cardId,
    version: scope?.versions.relations ?? NO_PAGES,
  });
  if (!scope) {
    return { relations: card.relations ?? [] };
  }
  return { relations: pages.items, pages };
}

const PEOPLE_SUBJECT = 'people';

/** As pessoas que podem ser responsáveis: as do documento ou os membros do espaço, lidos uma vez. */
export function useBoardPeople(board: Board): readonly BoardPerson[] {
  const scope = useBoardReadings();
  const readings = scope?.readings;
  const read = useMemo<PageReader<BoardPerson> | null>(
    () => (readings ? () => readings.people().then(singlePage) : null),
    [readings],
  );
  const pages = useReadPages({ read, subject: PEOPLE_SUBJECT, version: 0 });
  return scope ? pages.items : (board.config.people ?? []);
}
