import type { BlockData, BlockKind } from '../model/blocks';
import { takenDataKeys } from '../model/data-catalog';
import type { Declarations, EventDefinitionType } from '../model/declarations';
import { type EventPatch, requiredEntries } from '../model/event-data';
import { EVENT_DEFINITION_TYPES } from '../model/event-types';
import type { ProcessIssue } from '../model/issues';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import type { PanelCommands } from './panel-commands';

/** O Fim e o Lançar evento lançam; a borda de uma atividade e a espera capturam. */
export type EventRole = 'throw' | 'catch';

export interface EventCapability {
  readonly role: EventRole;
  /** Os tipos de definição que o catálogo de nós aceita no bloco. */
  readonly types: readonly EventDefinitionType[];
}

export const EVENT_CAPABILITY_BY_KIND: Readonly<
  Partial<Record<BlockKind, EventCapability>>
> = {
  end: { role: 'throw', types: EVENT_DEFINITION_TYPES },
  'throw-event': { role: 'throw', types: ['escalation', 'signal'] },
  exception: { role: 'catch', types: EVENT_DEFINITION_TYPES },
  'wait-event': { role: 'catch', types: ['signal'] },
};

/** O que as partes do editor de definições de um evento precisam saber do bloco. */
export interface EventBlock {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly role: EventRole;
  readonly types: readonly EventDefinitionType[];
  readonly declarations: Declarations;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
}

/** Grava uma ação sobre as definições como um passo próprio do desfazer. */
export function applyStep(block: EventBlock, patch: Partial<BlockData>) {
  const { node, commands } = block;
  commands.updateBlock({ nodeId: node.id, patch, typing: null });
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
