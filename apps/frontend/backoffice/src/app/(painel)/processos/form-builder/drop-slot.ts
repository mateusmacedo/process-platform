export interface SlotAtParams {
  /** Altura do ponteiro na tela. */
  readonly pointerY: number;
  /** Altura do meio de cada campo, na ordem da lista. */
  readonly middles: readonly number[];
}

/** Vão da lista em que o item cairia: 0 é antes do primeiro campo, e a quantidade de campos é depois do último. */
export function slotAt({ pointerY, middles }: SlotAtParams): number {
  return middles.filter((middle) => middle < pointerY).length;
}

export interface IndexInSlotParams {
  readonly slot: number;
  /** Posição de onde o campo sai. */
  readonly fromIndex: number;
}

/** Posição do campo depois de solto no vão: ao descer, a saída dele puxa os de baixo uma posição para cima. */
export function indexInSlot({ slot, fromIndex }: IndexInSlotParams): number {
  return slot > fromIndex ? slot - 1 : slot;
}
