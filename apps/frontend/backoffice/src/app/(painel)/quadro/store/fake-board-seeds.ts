import type {
  ArchivedData,
  BoardColor,
  BoardRuleName,
  CapacityWaitData,
  CardFieldValue,
  LabelData,
  WipData,
} from '@/shared/api/board-contract';
import type { ActivityEntryData } from '@/shared/api/card-extras-contract';
import type { UnknownRecord } from '@/shared/process/stored-values';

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
import type { FakeWorld } from './fake-board-world';
import { blankCard } from './fake-card-core';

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
  /** Sem ele, o card leva o próximo número da sequência do serviço simulado. */
  readonly number?: number;
  readonly description?: string;
  readonly parentId?: string;
  readonly typeId?: string;
  readonly fields?: Readonly<Record<string, CardFieldValue>>;
  readonly labelIds?: readonly string[];
  readonly dueDate?: string;
  readonly dueDone?: boolean;
  /** A pessoa responsável, pelo `personId` de um membro do espaço. */
  readonly assigneeId?: string;
  readonly checklist?: readonly FakeChecklistItem[];
  readonly blockedBy?: readonly string[];
  readonly relatedCardIds?: readonly string[];
  /** Com ele, o card está no arquivo, e continua na coluna para voltar. */
  readonly archived?: ArchivedData;
  readonly runId?: string;
  readonly startPending?: boolean;
  readonly delegatedTaskId?: string;
  /** A espera por vaga na coluna do marco, como o `board` a guarda no card. */
  readonly capacityWait?: CapacityWaitData;
  readonly comments?: readonly CommentSeed[];
  readonly attachments?: readonly AttachmentSeed[];
}

export interface ColumnSeed {
  readonly id: string;
  readonly name: string;
  readonly wip?: WipData;
  readonly hidden?: boolean;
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
  readonly rules?: readonly BoardRuleName[];
  readonly doneColumnId?: string;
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

const FILE_CONTENT = 'YWJj';

interface AttachmentFromParams {
  readonly seed: AttachmentSeed;
  readonly addedAt: string;
}

function attachmentFrom({
  seed,
  addedAt,
}: AttachmentFromParams): FakeAttachment {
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

/** O que o card semeado guarda além do texto e da coluna, com o padrão do serviço no que o teste não pediu. */
function cardExtrasFrom(seed: CardSeed): Partial<FakeCard> {
  return {
    description: seed.description ?? '',
    parentId: seed.parentId ?? null,
    typeId: seed.typeId ?? null,
    fields: { ...seed.fields },
    labelIds: [...(seed.labelIds ?? [])],
    dueDate: seed.dueDate ?? null,
    dueDone: seed.dueDone ?? false,
    assigneeId: seed.assigneeId ?? null,
    checklist: (seed.checklist ?? []).map((item) => ({ ...item })),
    blockedBy: [...(seed.blockedBy ?? [])],
    relatedCardIds: [...(seed.relatedCardIds ?? [])],
    archived: seed.archived ?? null,
    runId: seed.runId ?? null,
    startPending: seed.startPending ?? false,
    delegatedTaskId: seed.delegatedTaskId ?? null,
    capacityWait: seed.capacityWait ?? null,
    ...(seed.number === undefined ? {} : { number: seed.number }),
  };
}

export interface SeedParams<T> {
  readonly world: FakeWorld;
  readonly seed: T;
}

interface CardFromParams extends SeedParams<CardSeed> {
  readonly columnId: string;
}

function cardFrom({ world, seed, columnId }: CardFromParams): FakeCard {
  const createdAt = world.now();
  const comments: FakeComment[] = (seed.comments ?? []).map((comment) => ({
    ...comment,
    createdAt,
  }));
  const attachments = (seed.attachments ?? []).map((attachment) =>
    attachmentFrom({ seed: attachment, addedAt: createdAt }),
  );
  return blankCard({
    world,
    draft: {
      ...cardExtrasFrom(seed),
      id: seed.id,
      columnId,
      title: seed.title,
      comments,
      attachments,
    },
  });
}

function columnFrom({ world, seed }: SeedParams<ColumnSeed>): FakeColumn {
  return {
    id: seed.id,
    name: seed.name,
    wip: seed.wip ?? null,
    hidden: seed.hidden ?? false,
    locked: seed.locked ?? false,
    revision: 1,
    cards: (seed.cards ?? []).map((card) =>
      cardFrom({ world, seed: card, columnId: seed.id }),
    ),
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

/** O quadro semeado, com o padrão do serviço no que o teste não pediu. */
export function boardFrom({ world, seed }: SeedParams<BoardSeed>): FakeBoard {
  return {
    id: seed.id,
    name: seed.name,
    codePrefix: seed.codePrefix ?? 'QD',
    rules: [...(seed.rules ?? [])],
    doneColumnId: seed.doneColumnId ?? null,
    labels: [...(seed.labels ?? [])],
    cardTypes: (seed.cardTypes ?? []).map(cardTypeFrom),
    revision: 1,
    columns: (seed.columns ?? []).map((column) =>
      columnFrom({ world, seed: column }),
    ),
  };
}

export function activityFrom({
  world,
  seed,
}: SeedParams<ActivitySeed>): ActivityEntryData {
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
