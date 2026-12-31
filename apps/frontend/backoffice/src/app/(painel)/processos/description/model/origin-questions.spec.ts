import type { ItemOrigin } from './materialize';
import { originQuestions } from './origin-questions';

function origin(id: string, kind: string, sourceExcerpt = ''): ItemOrigin {
  return { ref: { nodeId: id }, id, kind, label: id, sourceExcerpt };
}

const BRANCH: ItemOrigin = {
  ...origin('b1', 'branch'),
  ref: { nodeId: 'alcada', branchId: 'b1' },
};
const FIELD: ItemOrigin = {
  ...origin('f1', 'number'),
  ref: { nodeId: 'pedido', fieldId: 'f1' },
};

describe('originQuestions', () => {
  it('não pergunta sobre o que tem trecho', () => {
    expect(originQuestions([origin('a', 'human-task', 'informa')])).toEqual([]);
  });

  it('pergunta uma vez por tarefa, aprovação, decisão, ramo e campo', () => {
    const items = [
      origin('a', 'human-task'),
      origin('b', 'approval'),
      origin('c', 'decision'),
      BRANCH,
      FIELD,
    ];

    expect(originQuestions(items)).toEqual(
      items.map((item) => ({ kind: 'item', item })),
    );
  });

  it('agrupa Início, Convergência e Fim numa pergunta só', () => {
    const closing = [
      origin('a', 'start'),
      origin('b', 'merge'),
      origin('c', 'end'),
    ];

    expect(originQuestions(closing)).toEqual([
      { kind: 'closingBlocks', items: closing },
    ]);
  });

  it('não agrupa nada quando os blocos de fechamento têm trecho', () => {
    expect(originQuestions([origin('a', 'end', 'encerrado')])).toEqual([]);
  });
});
