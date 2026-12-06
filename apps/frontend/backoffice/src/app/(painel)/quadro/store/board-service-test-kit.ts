import { succeeded } from '@/shared/api/api-result';
import type {
  BoardColor,
  CardFieldValue,
  LabelData,
  WipData,
} from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';
import type { ActivityEntryData } from '@/shared/api/card-extras-contract';
import type { UnknownRecord } from '@/shared/process/stored-values';

import { createFakeBoardApi } from './fake-board-api';
import { createFakeBoardCatalog } from './fake-board-catalog';
import {
  CURRENT_PERSON_ID,
  type FakeAttachment,
  type FakeBoard,
  type FakeCard,
  type FakeCardType,
  type FakeChecklistItem,
  type FakeColumn,
  type FakeComment,
} from './fake-board-records';
import {
  createFakeWorld,
  type FakePerson,
  type FakeWorld,
  type ReceivedCall,
  type SimulatedFailure,
} from './fake-board-world';
import { blankCard, createFakeCardCore } from './fake-card-core';
import { createFakeCardDetails } from './fake-card-details';
import { createFakeCardExtras } from './fake-card-extras';
import { createFakeCardTree } from './fake-card-tree';
import type { BoardServiceApi } from './intent-acceptance';

export { CURRENT_PERSON_ID, type ReceivedCall, type SimulatedFailure };

export interface CommentSeed {
  readonly id: string;
  readonly authorId: string;
  readonly text: string;
}

export interface AttachmentSeed {
  readonly id: string;
  readonly name: string;
  /** Sem ele, o anexo é um arquivo de 3 bytes. */
  readonly url?: string;
}

export interface CardSeed {
  readonly id: string;
  readonly title: string;
  readonly parentId?: string;
  readonly typeId?: string;
  readonly fields?: Readonly<Record<string, CardFieldValue>>;
  readonly labelIds?: readonly string[];
  /** A pessoa responsável, pelo `personId` de um membro do espaço. */
  readonly assigneeId?: string;
  readonly checklist?: readonly FakeChecklistItem[];
  readonly comments?: readonly CommentSeed[];
  readonly attachments?: readonly AttachmentSeed[];
}

export interface ColumnSeed {
  readonly id: string;
  readonly name: string;
  readonly wip?: WipData;
  readonly locked?: boolean;
  readonly cards?: readonly CardSeed[];
}

export interface CardTypeSeed {
  readonly id: string;
  readonly name: string;
  readonly color?: BoardColor;
  /** O recorte de JSON Schema dos campos; sem ele, o tipo não tem campos. */
  readonly fields?: UnknownRecord;
}

export interface BoardSeed {
  readonly id: string;
  readonly name: string;
  readonly codePrefix?: string;
  readonly columns?: readonly ColumnSeed[];
  readonly labels?: readonly LabelData[];
  readonly cardTypes?: readonly CardTypeSeed[];
}

/** Um registro do histórico, na ordem em que o teste o semeia: o mais recente primeiro. */
export interface ActivitySeed {
  readonly type: string;
  readonly body?: UnknownRecord;
  /** Sem ele, quem age é a pessoa do serviço simulado. */
  readonly actor?: string;
}

/**
 * O serviço `board` simulado em memória, na porta do quadro: guarda quadros, colunas e cards, e reproduz o que os
 * testes precisam das regras dele (revisão, limite da coluna, tipo com campos, arquivo, relações, comentários, recibo
 * da mesma chave), falhando quando o teste pede.
 */
export interface FakeBoardService extends BoardServiceApi {
  readonly calls: readonly ReceivedCall[];
  readonly seed: (board: BoardSeed) => void;
  /** Os membros do espaço, que podem ser responsáveis e dão o nome de quem agiu. */
  readonly seedMembers: (members: readonly FakePerson[]) => void;
  /** O histórico do card, do registro mais recente ao mais antigo. */
  readonly seedActivity: (
    cardId: string,
    entries: readonly ActivitySeed[],
  ) => void;
  /** A próxima chamada do método falha assim; a falha não consome a chave. */
  readonly failNext: (method: string, failure: SimulatedFailure) => void;
  /** Muda o card por fora, como outra pessoa, subindo a revisão dele. */
  readonly editElsewhere: (cardId: string, title: string) => void;
  /** Itens por página nas leituras paginadas. */
  pageSize: number;
}

const FILE_CONTENT = 'YWJj';

function attachmentFrom(seed: AttachmentSeed, addedAt: string): FakeAttachment {
  const isLink = seed.url !== undefined;
  return {
    id: seed.id,
    name: seed.name,
    kind: isLink ? 'link' : 'file',
    mediaType: isLink ? '' : 'text/plain',
    url: seed.url ?? null,
    content: isLink ? '' : FILE_CONTENT,
    addedBy: CURRENT_PERSON_ID,
    addedAt,
  };
}

function cardFrom(world: FakeWorld, seed: CardSeed, columnId: string) {
  const createdAt = world.now();
  const comments: FakeComment[] = (seed.comments ?? []).map((comment) => ({
    ...comment,
    createdAt,
  }));
  const card: FakeCard = blankCard(world, {
    id: seed.id,
    columnId,
    title: seed.title,
    parentId: seed.parentId ?? null,
    typeId: seed.typeId ?? null,
    fields: { ...seed.fields },
    labelIds: [...(seed.labelIds ?? [])],
    assigneeId: seed.assigneeId ?? null,
    checklist: (seed.checklist ?? []).map((item) => ({ ...item })),
    comments,
    attachments: (seed.attachments ?? []).map((attachment) =>
      attachmentFrom(attachment, createdAt),
    ),
  });
  return card;
}

function columnFrom(world: FakeWorld, seed: ColumnSeed): FakeColumn {
  return {
    id: seed.id,
    name: seed.name,
    wip: seed.wip ?? null,
    hidden: false,
    locked: seed.locked ?? false,
    revision: 1,
    cards: (seed.cards ?? []).map((card) => cardFrom(world, card, seed.id)),
  };
}

function cardTypeFrom(seed: CardTypeSeed): FakeCardType {
  return {
    id: seed.id,
    name: seed.name,
    color: seed.color ?? 'primary',
    fields: seed.fields ?? {},
    revision: 1,
  };
}

function boardFrom(world: FakeWorld, seed: BoardSeed): FakeBoard {
  return {
    id: seed.id,
    name: seed.name,
    codePrefix: seed.codePrefix ?? 'QD',
    rules: [],
    doneColumnId: null,
    labels: [...(seed.labels ?? [])],
    cardTypes: (seed.cardTypes ?? []).map(cardTypeFrom),
    legacyBindings: null,
    revision: 1,
    columns: (seed.columns ?? []).map((column) => columnFrom(world, column)),
  };
}

function activityFrom(world: FakeWorld, seed: ActivitySeed): ActivityEntryData {
  const number = world.sequence();
  return {
    eventId: `e-${number}`,
    type: seed.type,
    occurredAt: world.now(),
    actor: seed.actor ?? CURRENT_PERSON_ID,
    correlationId: `corr-${number}`,
    causationId: null,
    body: seed.body ?? {},
  };
}

export function createFakeBoardService(): FakeBoardService {
  const world = createFakeWorld();
  const cards: CardApi = {
    ...createFakeCardCore(world),
    ...createFakeCardDetails(world),
    ...createFakeCardTree(world),
    ...createFakeCardExtras(world),
  };
  return {
    board: { ...createFakeBoardApi(world), ...createFakeBoardCatalog(world) },
    cards,
    people: {
      workspace: () =>
        world.handle({ method: 'workspace' }, () =>
          succeeded({ members: world.members }),
        ),
    },
    calls: world.calls,
    get pageSize() {
      return world.settings.pageSize;
    },
    set pageSize(size: number) {
      world.settings.pageSize = size;
    },
    seed(seed) {
      world.boards.set(seed.id, boardFrom(world, seed));
    },
    seedMembers(members) {
      world.members.splice(0, world.members.length, ...members);
    },
    seedActivity(cardId, entries) {
      world.activity.set(
        cardId,
        entries.map((entry) => activityFrom(world, entry)),
      );
    },
    failNext: world.failNext,
    editElsewhere(cardId, title) {
      const found = world.findCard(cardId);
      if (found) {
        found.card.title = title;
        found.card.revision += 1;
      }
    },
  };
}
