import { ErrorState, LoadingState } from '@/shared/ui/states';

import type { BlockCatalog } from '../block-catalog';
import { useBlockCatalog } from '../block-catalog-context';
import { useDeclarations } from '../declarations-context';
import { kindOf } from '../model/block-specs';
import { hasEventDefinitions } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import { EventDefinitions } from './event-definitions';
import type { PanelCommands } from './panel-commands';

interface UnreadEventsProps {
  readonly catalog: Exclude<BlockCatalog, { readonly kind: 'ready' }>;
}

/** No lugar dos eventos do bloco, enquanto o catálogo não diz o que ele lança ou captura. */
function UnreadEvents({ catalog }: Readonly<UnreadEventsProps>) {
  if (catalog.kind === 'loading') {
    return <LoadingState rows={2} label="Carregando os eventos do bloco…" />;
  }
  return (
    <ErrorState
      message="Não foi possível carregar os eventos do bloco."
      detail={catalog.message}
      onRetry={catalog.retry}
    />
  );
}

function isTimeoutBoundary(node: ProcessNode): boolean {
  return (
    kindOf(node) === 'exception' && node.data.exceptionTrigger === 'timeout'
  );
}

export interface BlockEventsProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
}

/**
 * Os eventos que o bloco lança ou captura, com os tipos que o catálogo do serviço aceita nele. A borda de prazo só
 * mostra os que sobraram, para serem removidos, e o bloco que já tem eventos avisa enquanto o catálogo não chega.
 */
export function BlockEvents({
  node,
  graph,
  issues,
  commands,
}: Readonly<BlockEventsProps>) {
  const catalog = useBlockCatalog();
  const declarations = useDeclarations();
  const hasEvents = hasEventDefinitions(node.data);
  if (catalog.kind !== 'ready') {
    return hasEvents ? <UnreadEvents catalog={catalog} /> : null;
  }
  const kind = kindOf(node);
  const event = catalog.specs.find((spec) => spec.kind === kind)?.event;
  if (event === undefined || (isTimeoutBoundary(node) && !hasEvents)) {
    return null;
  }
  return (
    <EventDefinitions
      block={{
        node,
        graph,
        role: event.role,
        types: event.types,
        declarations,
        issues,
        commands,
      }}
    />
  );
}
