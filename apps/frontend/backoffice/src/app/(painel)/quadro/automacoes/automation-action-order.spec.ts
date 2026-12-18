import { describe, expect, it } from 'vitest';

import { moveAction } from './automation-action-order';
import { emptyAction } from './automation-draft';

const FIRST = emptyAction('move_card');
const SECOND = emptyAction('add_label');
const THIRD = emptyAction('set_field');

describe('moveAction', () => {
  it('troca a ação com a vizinha de baixo', () => {
    expect(moveAction([FIRST, SECOND, THIRD], 0, 1)).toEqual([
      SECOND,
      FIRST,
      THIRD,
    ]);
  });

  it('troca a ação com a vizinha de cima', () => {
    expect(moveAction([FIRST, SECOND, THIRD], 2, -1)).toEqual([
      FIRST,
      THIRD,
      SECOND,
    ]);
  });

  it('a primeira não sobe e a última não desce: a ordem volta como veio', () => {
    const actions = [FIRST, SECOND];

    expect(moveAction(actions, 0, -1)).toBe(actions);
    expect(moveAction(actions, 1, 1)).toBe(actions);
  });
});
