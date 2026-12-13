/** Um item do "para cada": a posição dele na lista de origem, a partir de zero, e o valor (ADR 0041). */
export interface CollectionItem {
  readonly index: number;
  /** Texto (a data como `AAAA-MM-DD`) ou número, como a lista de origem o guarda. */
  readonly value: string | number;
}

/**
 * O item como a pessoa lê: "Item 2: Caixa", pela posição a partir de 1 e o valor como veio.
 *
 * NOTE: sem o total, porque a tarefa e a ativação não o trazem; a data fica como `AAAA-MM-DD`, porque o item não diz o
 * tipo da lista de origem.
 */
export function collectionItemText(item: CollectionItem): string {
  return `Item ${item.index + 1}: ${item.value}`;
}
