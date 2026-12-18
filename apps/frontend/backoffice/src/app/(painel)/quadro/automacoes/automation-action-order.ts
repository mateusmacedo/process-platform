import type { ActionDraft } from './automation-draft';

/**
 * As ações com a de `index` trocada com a vizinha na direção dada. Fora da lista a ordem volta como veio: a tela
 * desabilita as setas nas bordas, e esta função não depende disso.
 */
export function moveAction(
  actions: readonly ActionDraft[],
  index: number,
  direction: -1 | 1,
): readonly ActionDraft[] {
  const target = index + direction;
  if (target < 0 || target >= actions.length) {
    return actions;
  }
  return actions.map((action, position) => {
    if (position === index) {
      return actions[target];
    }
    if (position === target) {
      return actions[index];
    }
    return action;
  });
}
