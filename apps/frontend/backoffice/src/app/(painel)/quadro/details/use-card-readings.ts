import { useMemo } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { saveFile } from '@/shared/process/save-file';

import { useBoardReadings } from '../board-readings-context';
import type { BoardCard, BoardPerson } from '../model/board';
import type { CardComment, CardRelation } from '../model/card-extras';
import type { ReadMoreState } from '../read-more';
import type {
  ActivityLine,
  CardAttachmentView,
  CardRelationView,
} from '../store/board-store';
import { type PageReader, singlePage, useReadPages } from '../use-read-pages';
import type { AttachmentItem } from './attachment-list';

export interface CardCommentsView {
  readonly comments: readonly CardComment[];
  /** Só quem escreveu remove o comentário. */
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
  /** Nome da automação que fez o efeito, quando uma automação o fez. */
  readonly automation?: string;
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

function attachmentOfService(attachment: CardAttachmentView): AttachmentItem {
  return {
    id: attachment.id,
    name: attachment.name,
    kind: attachment.kind,
    url: attachment.url,
    size: attachment.size,
  };
}

function lineOfService(line: ActivityLine): ActivityLineView {
  return {
    id: line.id,
    at: line.at,
    text: line.text,
    actor: line.actor,
    ...(line.automation === undefined ? {} : { automation: line.automation }),
  };
}

/** Os comentários do card, lidos aos poucos e relidos depois de comentar; fora do quadro do serviço, nenhum. */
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
    return { comments: [], canRemove: () => false };
  }
  return {
    comments: pages.items,
    canRemove: (comment) =>
      personId !== undefined && comment.authorId === personId,
    pages,
  };
}

/** Os anexos do card, com o arquivo baixado à parte; fora do quadro do serviço, nenhum. */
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
    return { attachments: [], count: 0 };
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

/** O histórico do card, do mais recente ao mais antigo, aos poucos, na ordem que o serviço dá. */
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
    return { lines: [] };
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
    return { relations: [] };
  }
  return { relations: pages.items, pages };
}

const PEOPLE_SUBJECT = 'people';

/** As pessoas que podem ser responsáveis: os membros do espaço, lidos uma vez. */
export function useBoardPeople(): readonly BoardPerson[] {
  const scope = useBoardReadings();
  const readings = scope?.readings;
  const read = useMemo<PageReader<BoardPerson> | null>(
    () => (readings ? () => readings.people().then(singlePage) : null),
    [readings],
  );
  const pages = useReadPages({ read, subject: PEOPLE_SUBJECT, version: 0 });
  return scope ? pages.items : [];
}
