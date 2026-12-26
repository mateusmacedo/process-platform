import { kindOf } from '../model/block-specs';
import type { BlockData } from '../model/blocks';
import { boundaryTrigger } from '../model/boundary';
import { takenDataKeys } from '../model/data-catalog';
import type {
  Declarations,
  EventRole,
  EventTriggerType,
} from '../model/declarations';
import { type EventPatch, requiredEntries } from '../model/event-data';
import type { ProcessIssue } from '../model/issues';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import type { PanelCommands } from './panel-commands';

/** O que as partes do editor de definições de um evento precisam saber do bloco. */
export interface EventBlock {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly role: EventRole;
  /** Os tipos de definição que o catálogo de nós aceita no bloco. */
  readonly types: readonly EventTriggerType[];
  readonly declarations: Declarations;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
}

/**
 * Grava uma ação sobre as definições como um passo próprio do desfazer. No evento de borda, o gatilho de quem não tem
 * definição sai com a primeira e volta quando a última sai.
 */
export function applyStep(block: EventBlock, patch: Partial<BlockData>) {
  const { node, commands } = block;
  const trigger =
    kindOf(node) === 'exception'
      ? boundaryTrigger({ ...node.data, ...patch })
      : {};
  commands.updateBlock({
    nodeId: node.id,
    patch: { ...patch, ...trigger },
    typing: null,
  });
}

/**
 * Grava a ação que traz uma definição nova ou uma declaração nova, já com a carga vazia ou a chave de captura que o `process`
 * exige.
 */
export function applyDefinitionStep(block: EventBlock, patch: EventPatch) {
  const { node, graph, declarations, role } = block;
  const required = requiredEntries({
    data: { ...node.data, ...patch },
    declarations,
    role,
    takenKeys: takenDataKeys(graph),
  });
  applyStep(block, { ...patch, ...required });
}
