import type { CardData } from '@/shared/api/board-contract';
import type {
  ActivityEntryData,
  AttachmentData,
  CommentData,
  RelationData,
} from '@/shared/api/card-extras-contract';

import { type ArchiveEntry, type Board, findCard } from '../model/board';
import type { CardComment } from '../model/card-extras';
import { type FactNames, factText } from '../model/fact-text';
import type {
  ActivityLine,
  CardAttachmentView,
  CardRelationView,
} from './board-store';
import { cardFromService } from './service-cards';

const RULE_ACTOR = 'system';
const RULE_ACTOR_NAME = 'Regra do quadro';

export function archiveEntryOf(card: CardData): ArchiveEntry {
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

export type NameOf = (personId: string) => string;

export interface ActivityNames {
  readonly nameOf: NameOf;
  readonly cardId: string;
}

export function relationOf(relation: RelationData): CardRelationView {
  return {
    boardId: relation.boardId,
    boardName: relation.boardName,
    cardId: relation.cardId,
    key: relation.code,
    title: relation.title,
    archived: relation.archived,
  };
}

interface CommentOfParams {
  readonly comment: CommentData;
  readonly nameOf: NameOf;
}

export function commentOf({ comment, nameOf }: CommentOfParams): CardComment {
  return {
    id: comment.id,
    at: comment.createdAt,
    author: nameOf(comment.authorId),
    authorId: comment.authorId,
    text: comment.text,
    revision: comment.revision,
  };
}

interface AttachmentOfParams {
  readonly attachment: AttachmentData;
  readonly nameOf: NameOf;
}

export function attachmentOf({
  attachment,
  nameOf,
}: AttachmentOfParams): CardAttachmentView {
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

interface FactNamesParams {
  readonly names: ActivityNames;
  /** O quadro na tela agora, de onde saem os nomes das colunas e dos tipos. */
  readonly board: () => Board | null;
}

function factNames({ names, board }: FactNamesParams): FactNames {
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

interface LineOfParams extends FactNamesParams {
  readonly entry: ActivityEntryData;
}

export function lineOf({ entry, names, board }: LineOfParams): ActivityLine {
  const byRule = entry.actor === RULE_ACTOR;
  return {
    id: entry.eventId,
    at: entry.occurredAt,
    text: factText({
      type: entry.type,
      body: entry.body,
      names: factNames({ names, board }),
    }),
    actor: byRule ? RULE_ACTOR_NAME : names.nameOf(entry.actor),
    byRule,
    ...(entry.automation === undefined
      ? {}
      : { automation: entry.automation.name }),
  };
}
