/** Onde as operações declaradas são escolhidas, para a remoção delas ser recusada com o motivo. */

import { namedNodes, type UsageParams } from './declaration-edits';
import type { EventDefinition } from './declarations';
import type { OperationCarrier } from './operation-refs';

export interface OperationUsageParams extends UsageParams {
  readonly operationIds: readonly string[];
}

/** Os blocos e as definições de mensagem que escolheram uma das operações. */
export function operationUsage(params: OperationUsageParams): string[] {
  const { graph, declarations, operationIds } = params;
  const removed = new Set<string | undefined>(operationIds);
  const chooses = ({ operationRef }: OperationCarrier) =>
    removed.has(operationRef);
  const defines = (definition: EventDefinition) =>
    definition.type === 'message' && chooses(definition);
  const reusable = declarations.eventDefinitions
    .filter(defines)
    .map(() => 'uma definição reutilizável');
  const blocks = namedNodes(graph)
    .filter(
      ({ node }) =>
        chooses(node.data) || (node.data.eventDefinitions ?? []).some(defines),
    )
    .map(({ name }) => `bloco "${name}"`);
  return [...reusable, ...blocks];
}
