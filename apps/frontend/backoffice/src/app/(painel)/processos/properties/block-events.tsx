import { ErrorState, LoadingState } from '@/shared/ui/states';

import type { BlockCatalog } from '../block-catalog';
import { useBlockCatalog } from '../block-catalog-context';
import { useDeclarations } from '../declarations-context';
import { kindOf } from '../model/block-specs';
import { hasEventDefinitions } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import type { EventBlock } from './event-block';
import { EventDefinitions } from './event-definitions';
import type { PanelCommands } from './panel-commands';
import { StartTriggerFields } from './start-trigger-fields';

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

export interface BlockEventsProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
  /** O canvas aberto é o de um subprocesso. */
  readonly nested?: boolean;
}

/**
 * Os eventos que o bloco lança ou captura, com os tipos que o catálogo do serviço aceita nele. O bloco que já tem
 * eventos avisa enquanto o catálogo não chega, e o Início também, porque sem o catálogo não há gatilho a oferecer.
 */
export function BlockEvents({
  node,
  graph,
  issues,
  commands,
  nested = false,
}: Readonly<BlockEventsProps>) {
  const catalog = useBlockCatalog();
  const declarations = useDeclarations();
  const kind = kindOf(node);
  const hasEvents = kind === 'start' || hasEventDefinitions(node.data);
  if (catalog.kind !== 'ready') {
    return hasEvents ? <UnreadEvents catalog={catalog} /> : null;
  }
  const event = catalog.specs.find((spec) => spec.kind === kind)?.event;
  if (event === undefined) {
    return null;
  }
  const block: EventBlock = {
    node,
    graph,
    role: event.role,
    types: event.types,
    declarations,
    issues,
    commands,
  };
  return kind === 'start' ? (
    <StartTriggerFields block={block} nested={nested} />
  ) : (
    <EventDefinitions block={block} />
  );
}
