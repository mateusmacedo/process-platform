import type { CollectionItem } from '@/shared/process/collection-item';
import { isCount, isRecord } from '@/shared/process/stored-values';

function isItemValue(value: unknown): value is string | number {
  return (
    typeof value === 'string' ||
    (typeof value === 'number' && Number.isFinite(value))
  );
}

/**
 * Lê o item do "para cada" (`item`) que a tarefa do `task`, a ativação do `run` e a etapa aberta da simulação do
 * `process` trazem: `null` nas demais etapas e no item fora do formato, que fica de fora sem derrubar o resto, porque
 * o item é só informativo.
 */
export function toCollectionItem(value: unknown): CollectionItem | null {
  if (!isRecord(value)) {
    return null;
  }
  const { index } = value;
  const itemValue = value.value;
  if (!isCount(index) || !isItemValue(itemValue)) {
    return null;
  }
  return { index, value: itemValue };
}
