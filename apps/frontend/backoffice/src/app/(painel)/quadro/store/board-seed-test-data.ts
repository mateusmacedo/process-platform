import type {
  ArchivedData,
  BoardRuleName,
  WipData,
} from '@/shared/api/board-contract';
import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import { isStoredFile } from '../model/attachments';
import type {
  ArchiveEntry,
  Board,
  BoardCard,
  BoardCardType,
  BoardLane,
  BoardRules,
  CardAttachment,
  CardComment,
} from '../model/board';
import { schemaOfFields } from './card-type-fields';
import { CURRENT_PERSON_ID } from './fake-board-records';
import type {
  AttachmentSeed,
  BoardSeed,
  CardSeed,
  CardTypeSeed,
  ColumnSeed,
  CommentSeed,
} from './fake-board-seeds';
import type { FakePerson } from './fake-board-world';
import { legacyBindingsValue } from './service-catalog';

/** O quadro que a tela abre nos testes: o único do serviço simulado. */
export const SCREEN_BOARD_ID = 'b-1';
export const SCREEN_BOARD_NAME = 'Quadro principal';

const RULE_NAMES: readonly BoardRuleName[] = [
  'parentWaitsChildren',
  'parentFollowsChildren',
  'doneWaitsProcess',
  'processEndMovesCard',
  'doneWaitsBlockers',
  'childInherits',
];

/** O valor como ele chega pela rede, só com o que o JSON leva; sem valor quando não é um objeto. */
function wireRecord(
  value: object | null | undefined,
): UnknownRecord | undefined {
  if (value === null || value === undefined) {
    return undefined;
  }
  const parsed: unknown = JSON.parse(JSON.stringify(value));
  return isRecord(parsed) ? parsed : undefined;
}

function commentSeed(comment: CardComment): CommentSeed {
  return {
    id: comment.id,
    authorId: comment.authorId ?? CURRENT_PERSON_ID,
    text: comment.text,
  };
}

function attachmentSeed(attachment: CardAttachment): AttachmentSeed {
  if (isStoredFile(attachment)) {
    return { id: attachment.id, name: attachment.name };
  }
  return { id: attachment.id, name: attachment.name, url: attachment.url };
}

function cardSeed(card: BoardCard, archived?: ArchivedData): CardSeed {
  return {
    id: card.id,
    title: card.title,
    number: card.number,
    description: card.description,
    parentId: card.parentId,
    typeId: card.typeId,
    fields: card.fields,
    labelIds: card.labelIds,
    dueDate: card.dueDate,
    dueDone: card.dueDone,
    assigneeId: card.assigneeId,
    checklist: card.checklist,
    blockedBy: card.blockedBy,
    relatedCardIds: card.relatedCardIds,
    archived,
    legacyProcess: wireRecord(card.process),
    legacyStepOf: wireRecord(card.stepOf),
    comments: card.comments?.map(commentSeed),
    attachments: card.attachments?.map(attachmentSeed),
  };
}

interface ArchivedSeedsParams {
  readonly archive: readonly ArchiveEntry[];
  readonly laneId: string;
}

/**
 * Os cards arquivados que saíram da coluna: no serviço eles continuam nela, marcados com a raiz do que foi arquivado
 * junto.
 */
function archivedSeeds(params: ArchivedSeedsParams): CardSeed[] {
  const seeds: CardSeed[] = [];
  for (const entry of params.archive) {
    const rootId = entry.cards[0]?.card.id ?? entry.id;
    const archived = { at: entry.archivedAt, rootId };
    for (const item of entry.cards) {
      if (item.laneId === params.laneId) {
        seeds.push(cardSeed(item.card, archived));
      }
    }
  }
  return seeds;
}

function wipOf(lane: BoardLane): WipData | undefined {
  if (lane.wipLimit === undefined) {
    return undefined;
  }
  return { limit: lane.wipLimit, strict: lane.wipStrict === true };
}

function columnSeed(
  lane: BoardLane,
  archive: readonly ArchiveEntry[],
): ColumnSeed {
  const active = lane.cards.map((card) => cardSeed(card));
  const archived = archivedSeeds({ archive, laneId: lane.id });
  return {
    id: lane.id,
    name: lane.title,
    wip: wipOf(lane),
    hidden: lane.hidden,
    locked: lane.locked,
    cards: [...active, ...archived],
  };
}

function ruleNamesOf(rules: BoardRules | undefined): BoardRuleName[] {
  const names: BoardRuleName[] = [];
  for (const name of RULE_NAMES) {
    if (rules?.[name] === true) {
      names.push(name);
    }
  }
  return names;
}

function cardTypeSeed(type: BoardCardType): CardTypeSeed {
  return {
    id: type.id,
    name: type.name,
    color: type.color,
    fields: type.fields ? schemaOfFields(type.fields) : undefined,
  };
}

/**
 * A semente do serviço simulado com o quadro da tela: o inverso do que o painel lê do serviço, com os processos, a
 * etapa delegada e os inícios automáticos nos campos de transição.
 */
export function boardSeedOf(board: Board): BoardSeed {
  const bindings = legacyBindingsValue({
    startBindings: board.config.startBindings,
    processes: board.processes,
  });
  return {
    id: SCREEN_BOARD_ID,
    name: SCREEN_BOARD_NAME,
    codePrefix: board.config.keyPrefix,
    rules: ruleNamesOf(board.config.rules),
    doneColumnId: board.config.doneLaneId,
    labels: board.labels,
    cardTypes: board.config.cardTypes?.map(cardTypeSeed),
    legacyBindings: wireRecord(bindings),
    columns: board.lanes.map((lane) => columnSeed(lane, board.archive)),
  };
}

/** As pessoas do quadro como membros do espaço no serviço simulado. */
export function boardMembersOf(board: Board): FakePerson[] {
  const members: FakePerson[] = [];
  for (const person of board.config.people ?? []) {
    members.push({ personId: person.id, name: person.name });
  }
  return members;
}
