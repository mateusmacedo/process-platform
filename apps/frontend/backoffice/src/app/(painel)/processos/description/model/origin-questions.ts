import type { ItemOrigin } from './materialize';

export type OriginQuestion =
  | { readonly kind: 'item'; readonly item: ItemOrigin }
  | {
      /** Início, Fim e Convergência, numa pergunta só. */
      readonly kind: 'closingBlocks';
      readonly items: readonly ItemOrigin[];
    };

const CLOSING_KINDS: ReadonlySet<string> = new Set(['start', 'merge', 'end']);

/** As perguntas "Manter?" do que não tem trecho de origem. */
export function originQuestions(
  origins: readonly ItemOrigin[],
): readonly OriginQuestion[] {
  const questions: OriginQuestion[] = [];
  const closing: ItemOrigin[] = [];
  for (const item of origins) {
    if (item.sourceExcerpt !== '') {
      continue;
    }
    if (CLOSING_KINDS.has(item.kind)) {
      closing.push(item);
    } else {
      questions.push({ kind: 'item', item });
    }
  }
  if (closing.length > 0) {
    questions.push({ kind: 'closingBlocks', items: closing });
  }
  return questions;
}
