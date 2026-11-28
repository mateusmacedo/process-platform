import { relationChanges } from './activity-links';
import { activityText } from './activity-text';
import type { CardRelation } from './board';
import { cardOf, processBoard } from './process-test-data';
import { mirrorRelation, relatedCardsOf } from './relation-mirror';
import {
  addRelation,
  hasRelation,
  relationText,
  removeRelation,
  toRelations,
} from './relations';

const AT = '2026-11-26T12:00:00.000Z';

const notebooks: CardRelation = {
  boardId: 'board-1',
  boardName: 'Compras',
  cardId: 'card-1',
  key: 'CMP-1',
  title: 'Notebooks',
};

function board() {
  return processBoard({
    todo: [{ id: 'a', title: 'Admissão da Marina', number: 3 }],
    doing: [{ id: 'b', title: 'Outro card', number: 4 }],
  });
}

describe('addRelation', () => {
  it('acrescenta a relação ao card', () => {
    const lanes = addRelation({
      lanes: board().lanes,
      cardId: 'a',
      relation: notebooks,
    });

    const card = cardOf({ board: { ...board(), lanes }, cardId: 'a' });
    expect(card.relations).toEqual([notebooks]);
  });

  it('repetir a mesma relação não muda o quadro', () => {
    const once = addRelation({
      lanes: board().lanes,
      cardId: 'a',
      relation: notebooks,
    });

    expect(addRelation({ lanes: once, cardId: 'a', relation: notebooks })).toBe(
      once,
    );
  });

  it('atualiza a cópia do título quando a relação já existe', () => {
    const once = addRelation({
      lanes: board().lanes,
      cardId: 'a',
      relation: notebooks,
    });
    const renamed = { ...notebooks, title: 'Notebooks para as admissões' };

    const lanes = addRelation({ lanes: once, cardId: 'a', relation: renamed });

    const card = cardOf({ board: { ...board(), lanes }, cardId: 'a' });
    expect(card.relations).toEqual([renamed]);
  });
});

describe('removeRelation', () => {
  it('tira a relação e deixa o card sem a lista quando era a última', () => {
    const once = addRelation({
      lanes: board().lanes,
      cardId: 'a',
      relation: notebooks,
    });

    const lanes = removeRelation({
      lanes: once,
      cardId: 'a',
      target: notebooks,
    });

    const card = cardOf({ board: { ...board(), lanes }, cardId: 'a' });
    expect(card.relations).toBeUndefined();
    expect(hasRelation({ card, target: notebooks })).toBe(false);
  });

  it('mantém as outras relações do card', () => {
    const other = { ...notebooks, cardId: 'card-2', key: 'CMP-2' };
    let lanes = addRelation({
      lanes: board().lanes,
      cardId: 'a',
      relation: notebooks,
    });
    lanes = addRelation({ lanes, cardId: 'a', relation: other });

    lanes = removeRelation({ lanes, cardId: 'a', target: notebooks });

    const card = cardOf({ board: { ...board(), lanes }, cardId: 'a' });
    expect(card.relations).toEqual([other]);
  });

  it('sem a relação, devolve as mesmas colunas', () => {
    const lanes = board().lanes;

    expect(removeRelation({ lanes, cardId: 'a', target: notebooks })).toBe(
      lanes,
    );
  });
});

describe('toRelations', () => {
  it('lê as relações gravadas sem repetir o mesmo card e descarta as estragadas', () => {
    const read = toRelations([
      notebooks,
      { ...notebooks, title: 'Repetida' },
      { boardId: 'board-2' },
      'texto',
    ]);

    expect(read).toEqual([notebooks]);
  });

  it('sem lista, não há relações', () => {
    expect(toRelations(undefined)).toBeUndefined();
  });
});

describe('histórico das relações', () => {
  it('registra a relação que entrou e a que saiu', () => {
    const before = cardOf({ board: board(), cardId: 'a' });
    const after = { ...before, relations: [notebooks] };

    expect(relationChanges({ before, after, at: AT })).toEqual([
      { at: AT, kind: 'relation-added', relation: 'CMP-1 Notebooks (Compras)' },
    ]);
    expect(relationChanges({ before: after, after: before, at: AT })).toEqual([
      {
        at: AT,
        kind: 'relation-removed',
        relation: 'CMP-1 Notebooks (Compras)',
      },
    ]);
    expect(relationChanges({ before, after: before, at: AT })).toEqual([]);
  });

  it('escreve o registro em PT-BR', () => {
    const relation = relationText(notebooks);

    expect(activityText({ at: AT, kind: 'relation-added', relation })).toBe(
      'Passou a se relacionar com CMP-1 Notebooks (Compras).',
    );
    expect(activityText({ at: AT, kind: 'relation-removed', relation })).toBe(
      'Deixou de se relacionar com CMP-1 Notebooks (Compras).',
    );
  });
});

describe('mirrorRelation', () => {
  it('grava a outra ponta com o registro no histórico do card de destino', () => {
    const outcome = mirrorRelation({
      board: board(),
      cardId: 'a',
      relation: notebooks,
      mode: 'add',
      at: AT,
    });

    if (outcome.kind !== 'changed') {
      throw new Error('A outra ponta não foi gravada.');
    }
    const card = cardOf({ board: outcome.board, cardId: 'a' });
    expect(card.relations).toEqual([notebooks]);
    expect(card.activity?.at(-1)).toEqual({
      at: AT,
      kind: 'relation-added',
      relation: 'CMP-1 Notebooks (Compras)',
    });
  });

  it('não muda nada quando a ponta já está gravada ou já saiu', () => {
    expect(
      mirrorRelation({
        board: board(),
        cardId: 'a',
        relation: notebooks,
        mode: 'remove',
        at: AT,
      }),
    ).toEqual({ kind: 'unchanged' });
  });

  it('avisa quando o card de destino não está nas colunas', () => {
    expect(
      mirrorRelation({
        board: board(),
        cardId: 'sumiu',
        relation: notebooks,
        mode: 'add',
        at: AT,
      }),
    ).toEqual({ kind: 'missing' });
  });
});

describe('relatedCardsOf', () => {
  it('lista os cards das colunas com o código e a coluna', () => {
    expect(relatedCardsOf(board())).toEqual([
      {
        id: 'a',
        key: 'QD-3',
        title: 'Admissão da Marina',
        laneTitle: 'A fazer',
      },
      { id: 'b', key: 'QD-4', title: 'Outro card', laneTitle: 'Em andamento' },
    ]);
  });
});
