/**
 * As revisões lidas de cada recurso do quadro (o quadro, as colunas e os cards), para o `If-Match` das edições. A
 * lista de quadros e o quadro aberto dividem o mesmo caderno, porque os dois mudam a revisão do quadro.
 */
export interface RevisionNote {
  readonly key: string;
  readonly revision: number;
}

export interface RevisionBook {
  readonly of: (key: string) => number | undefined;
  readonly note: (note: RevisionNote) => void;
}

export function createRevisionBook(): RevisionBook {
  const revisions = new Map<string, number>();
  return {
    of: (key) => revisions.get(key),
    note: ({ key, revision }) => {
      if (revision > 0) {
        revisions.set(key, revision);
      }
    },
  };
}

export function boardRevisionKey(boardId: string): string {
  return `board:${boardId}`;
}

export function columnRevisionKey(columnId: string): string {
  return `column:${columnId}`;
}

export function cardRevisionKey(cardId: string): string {
  return `card:${cardId}`;
}

export function cardTypeRevisionKey(typeId: string): string {
  return `card-type:${typeId}`;
}
