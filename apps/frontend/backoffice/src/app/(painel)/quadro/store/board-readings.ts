import type { ApiResult } from '@/shared/api/api-result';
import type { Page } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';

import type { Board, BoardPerson } from '../model/board';
import {
  type ActivityNames,
  archiveEntryOf,
  attachmentOf,
  commentOf,
  lineOf,
  type NameOf,
  relationOf,
} from './board-reading-views';
import type { BoardReadings, Reading, ReadPage } from './board-store';
import type { BoardScope } from './intent-acceptance';

export interface BoardReadingsParams {
  readonly scope: BoardScope;
  /** O quadro na tela agora, de onde saem os nomes das colunas e dos tipos. */
  readonly board: () => Board | null;
}

const UNKNOWN_PERSON = 'Pessoa fora do espaço';
const UNNAMED_FILE = 'anexo';

interface ReadingOfParams<T, R> {
  readonly result: ApiResult<T>;
  readonly map: (value: T) => R;
}

function readingOf<T, R>({ result, map }: ReadingOfParams<T, R>): Reading<R> {
  if (!result.ok) {
    return { ok: false, message: boardErrorMessage(result.error) };
  }
  return { ok: true, value: map(result.value) };
}

interface PageOfParams<T, R> {
  readonly page: Page<T>;
  readonly map: (item: T) => R;
}

function pageOf<T, R>({ page, map }: PageOfParams<T, R>): ReadPage<R> {
  return { items: page.items.map(map), nextCursor: page.nextCursor };
}

/** Os membros do espaço, lidos uma vez, e o nome de cada pessoa por eles. */
interface PeopleReader {
  readonly readPeople: () => Promise<Reading<readonly BoardPerson[]>>;
  /** O nome pela pessoa; quem saiu do espaço aparece como "Pessoa fora do espaço". */
  readonly personNames: () => Promise<NameOf>;
}

function createPeopleReader(scope: BoardScope): PeopleReader {
  const { api, workspaceId } = scope;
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

  async function personNames(): Promise<NameOf> {
    const read = await readPeople();
    const names = new Map<string, string>();
    for (const person of read.ok ? read.value : []) {
      names.set(person.id, person.name);
    }
    return (personId) => names.get(personId) ?? UNKNOWN_PERSON;
  }

  return { readPeople, personNames };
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
  const { readPeople, personNames } = createPeopleReader(scope);

  return {
    async archive(cursor) {
      const result = await api.cards.listArchive({
        workspaceId,
        boardId,
        cursor,
      });
      return readingOf({
        result,
        map: (page) => pageOf({ page, map: archiveEntryOf }),
      });
    },
    async relations(cardId) {
      const result = await api.cards.listRelations({ workspaceId, cardId });
      return readingOf({ result, map: (items) => items.map(relationOf) });
    },
    async comments({ cardId, cursor }) {
      const result = await api.cards.listComments({
        workspaceId,
        cardId,
        cursor,
      });
      const nameOf = await personNames();
      return readingOf({
        result,
        map: (page) =>
          pageOf({ page, map: (comment) => commentOf({ comment, nameOf }) }),
      });
    },
    async attachments(cardId) {
      const result = await api.cards.listAttachments({ workspaceId, cardId });
      const nameOf = await personNames();
      return readingOf({
        result,
        map: (items) =>
          items.map((attachment) => attachmentOf({ attachment, nameOf })),
      });
    },
    async download({ cardId, attachmentId }) {
      const result = await api.cards.downloadAttachment({
        workspaceId,
        cardId,
        attachmentId,
      });
      return readingOf({
        result,
        map: (file) => ({
          blob: file.blob,
          fileName: file.fileName ?? UNNAMED_FILE,
        }),
      });
    },
    async activity({ cardId, cursor }) {
      const result = await api.cards.listActivity({
        workspaceId,
        cardId,
        cursor,
      });
      const nameOf = await personNames();
      const names: ActivityNames = { nameOf, cardId };
      return readingOf({
        result,
        map: (page) =>
          pageOf({ page, map: (entry) => lineOf({ entry, names, board }) }),
      });
    },
    people: readPeople,
  };
}
