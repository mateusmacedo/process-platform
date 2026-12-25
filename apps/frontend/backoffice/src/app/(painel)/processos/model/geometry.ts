/**
 * A caixa nominal de um bloco, para centralizar, alinhar e organizar sem medir a tela. O evento e o desvio têm sempre
 * esta caixa, invisível, com a forma no centro; a atividade começa nela e cresce com o texto.
 */
export const BLOCK_SIZE = { width: 180, height: 64 } as const;

/** Quanto do círculo da exceção fica para cima da borda inferior da tarefa a que ela está presa. */
export const EXCEPTION_OVERLAP = 16;

/** Passo da grade do canvas; posições organizadas caem nela. */
export const GRID_STEP = 16;

/** Valor arredondado para o ponto mais próximo da grade. */
export function snapToGrid(value: number): number {
  return Math.round(value / GRID_STEP) * GRID_STEP;
}
