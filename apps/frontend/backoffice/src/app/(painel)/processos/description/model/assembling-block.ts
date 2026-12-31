import type { SuggestionPart } from '@/shared/api/assistance-contract';
import { toPartContent } from '@/shared/api/assistance-contract-readers';

/** O identificador temporário do bloco em que a última parte revelada mexeu; a chamada só vale com o pedido aberto. */
export function assemblingBlock(
  parts: readonly SuggestionPart[],
): string | undefined {
  const last = parts
    .flatMap((part) => toPartContent(part.content).operations)
    .at(-1);
  if (last === undefined) {
    return undefined;
  }
  const creates = last.type === 'addStep' || last.type === 'insertStep';
  return creates ? last.id : last.nodeId;
}
