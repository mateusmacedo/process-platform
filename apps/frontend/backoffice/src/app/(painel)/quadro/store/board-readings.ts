import type { ApiResult } from '@/shared/api/api-result';
import type { CardData, Page } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import type {
  ActivityEntryData,
  AttachmentData,
  CommentData,
  RelationData,
} from '@/shared/api/card-extras-contract';

import {
  type ArchiveEntry,
  type Board,
  type BoardPerson,
  type CardComment,
  findCard,
} from '../model/board';
import { type FactNames, factText } from '../model/fact-text';
import type {
  ActivityLine,
  BoardReadings,
  CardAttachmentView,
  CardRelationView,
  Reading,
  ReadPage,
} from './board-store';
import type { BoardScope } from './intent-acceptance';
import { cardFromService } from './service-cards';

export interface BoardReadingsParams {
  readonly scope: BoardScope;
  /** O quadro na tela agora, de onde saem os nomes das colunas e dos tipos. */
  readonly board: () => Board | null;
}

const RULE_ACTOR = 'system';
const RULE_ACTOR_NAME = 'Regra do quadro';
const UNKNOWN_PERSON = 'Pessoa fora do espaço';
const UNNAMED_FILE = 'anexo';

function readingOf<T, R>(
  result: ApiResult<T>,
  map: (value: T) => R,
): Reading<R> {
  if (!result.ok) {
    return { ok: false, message: boardErrorMessage(result.error) };
  }
  return { ok: true, value: map(result.value) };
}

function pageOf<T, R>(page: Page<T>, map: (item: T) => R): ReadPage<R> {
  return { items: page.items.map(map), nextCursor: page.nextCursor };
}

function archiveEntryOf(card: CardData): ArchiveEntry {
  return {
    id: card.id,
    archivedAt: card.archived?.at ?? '',
    cards: [{ card: cardFromService(card), laneId: card.columnId }],
  };
}

interface FieldTitlesParams {
  readonly board: Board | null;
  readonly cardId: string;
}

/** O rótulo de cada campo pelo nome, no tipo do card; sem o card na tela, como o arquivado, em qualquer tipo do quadro. */
function fieldTitles(
  params: FieldTitlesParams,
): (name: string) => string | undefined {
  const { board, cardId } = params;
  const types = board?.config.cardTypes ?? [];
  const typeId = board
    ? findCard({ lanes: board.lanes, cardId })?.card.typeId
    : undefined;
  const ownType = types.find((type) => type.id === typeId);
  const searched = ownType ? [ownType] : types;
  return (name) => {
    for (const type of searched) {
      const field = type.fields?.find((item) => item.name === name);
      if (field) {
        return field.title;
      }
    }
    return undefined;
  };
}

interface ActivityNames {
  readonly nameOf: (personId: string) => string;
  readonly cardId: string;
}

function relationOf(relation: RelationData): CardRelationView {
  return {
    boardId: relation.boardId,
    boardName: relation.boardName,
    cardId: relation.cardId,
    key: relation.code,
    title: relation.title,
    archived: relation.archived,
  };
}

/**
 * Adaptador das leituras à parte do quadro no serviço `board`: o arquivo do quadro, e as relações, os comentários, os
 * anexos e o histórico de um card. Os nomes das pessoas vêm dos membros do espaço, lidos uma vez; quem saiu do espaço
 * aparece como "Pessoa fora do espaço".
 */
export function createBoardReadings(
  params: BoardReadingsParams,
): BoardReadings {
  const { scope, board } = params;
  const { api, workspaceId, boardId } = scope;
  let people: readonly BoardPerson[] | null = null;

  async function readPeople(): Promise<Reading<readonly BoardPerson[]>> {
    if (people !== null) {
      return { ok: true, value: people };
    }
    const result = await api.people.workspace(workspaceId);
    if (!result.ok) {
      return { ok: false, message: boardErrorMessage(result.error) };
    }
    const read: BoardPerson[] = [];
    for (const member of result.value.members) {
      read.push({ id: member.personId, name: member.name });
    }
    people = read;
    return { ok: true, value: read };
  }

  async function personNames(): Promise<(personId: string) => string> {
    const read = await readPeople();
    const names = new Map<string, string>();
    for (const person of read.ok ? read.value : []) {
      names.set(person.id, person.name);
    }
    return (personId) => names.get(personId) ?? UNKNOWN_PERSON;
  }

  function factNames(names: ActivityNames): FactNames {
    const current = board();
    return {
      lane: (columnId) =>
        current?.lanes.find((lane) => lane.id === columnId)?.title,
      cardType: (typeId) =>
        current?.config.cardTypes?.find((type) => type.id === typeId)?.name,
      person: names.nameOf,
      field: fieldTitles({ board: current, cardId: names.cardId }),
    };
  }

  function lineOf(
    entry: ActivityEntryData,
    names: ActivityNames,
  ): ActivityLine {
    const byRule = entry.actor === RULE_ACTOR;
    return {
      id: entry.eventId,
      at: entry.occurredAt,
      text: factText({
        type: entry.type,
        body: entry.body,
        names: factNames(names),
      }),
      actor: byRule ? RULE_ACTOR_NAME : names.nameOf(entry.actor),
      byRule,
    };
  }

  function commentOf(
    comment: CommentData,
    nameOf: (personId: string) => string,
  ): CardComment {
    return {
      id: comment.id,
      at: comment.createdAt,
      author: nameOf(comment.authorId),
      authorId: comment.authorId,
      text: comment.text,
    };
  }

  function attachmentOf(
    attachment: AttachmentData,
    nameOf: (personId: string) => string,
  ): CardAttachmentView {
    return {
      id: attachment.id,
      name: attachment.name,
      kind: attachment.kind,
      url: attachment.url ?? undefined,
      size: attachment.size ?? undefined,
      at: attachment.addedAt,
      addedBy: nameOf(attachment.addedBy),
    };
  }

  return {
    async archive(cursor) {
      const result = await api.cards.listArchive({
        workspaceId,
        boardId,
        cursor,
      });
      return readingOf(result, (page) => pageOf(page, archiveEntryOf));
    },
    async relations(cardId) {
      const result = await api.cards.listRelations({ workspaceId, cardId });
      return readingOf(result, (items) => items.map(relationOf));
    },
    async comments({ cardId, cursor }) {
      const result = await api.cards.listComments({
        workspaceId,
        cardId,
        cursor,
      });
      const nameOf = await personNames();
      return readingOf(result, (page) =>
        pageOf(page, (comment) => commentOf(comment, nameOf)),
      );
    },
    async attachments(cardId) {
      const result = await api.cards.listAttachments({ workspaceId, cardId });
      const nameOf = await personNames();
      return readingOf(result, (items) =>
        items.map((attachment) => attachmentOf(attachment, nameOf)),
      );
    },
    async download({ cardId, attachmentId }) {
      const result = await api.cards.downloadAttachment({
        workspaceId,
        cardId,
        attachmentId,
      });
      return readingOf(result, (file) => ({
        blob: file.blob,
        fileName: file.fileName ?? UNNAMED_FILE,
      }));
    },
    async activity({ cardId, cursor }) {
      const result = await api.cards.listActivity({
        workspaceId,
        cardId,
        cursor,
      });
      const nameOf = await personNames();
      return readingOf(result, (page) =>
        pageOf(page, (entry) => lineOf(entry, { nameOf, cardId })),
      );
    },
    people: readPeople,
  };
}
