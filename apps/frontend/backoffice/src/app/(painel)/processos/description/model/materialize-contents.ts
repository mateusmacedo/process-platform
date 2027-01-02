import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import { setActivityInput } from '../../model/activity-inputs';
import { kindOf } from '../../model/block-specs';
import type { EndOutcome, GraphNode } from '../../model/blocks';
import { STEPS_ROOT } from '../../model/expression-roots';
import { citedPieces } from './cited-text';
import { readData } from './materialize-read';
import {
  type Assembly,
  type AssemblyStage,
  findNode,
  identityFor,
  replaceNode,
} from './materialize-state';

const OUTCOMES: ReadonlySet<string> = new Set<EndOutcome>([
  'completed',
  'rejected',
  'cancelled',
  'expired',
  'other',
]);

export function applyOutcomes({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    const { type, nodeId, value, label } = operation;
    const node =
      type === 'setOutcome' ? findNode({ assembly, nodeId }) : undefined;
    if (node === undefined || kindOf(node) !== 'end' || !OUTCOMES.has(value)) {
      continue;
    }
    const outcome = value as EndOutcome;
    const outcomeLabel = outcome === 'other' ? label : undefined;
    replaceNode({
      assembly,
      node: { ...node, data: { ...node.data, outcome, outcomeLabel } },
    });
  }
}

function activityPatch({ assembly, node, id }: ActivityChoice) {
  return (
    assembly.sources.activities?.switchTo(node.data, id) ?? {
      activityType: id,
      connectionId: undefined,
      inputMappings: undefined,
    }
  );
}

interface ActivityChoice {
  readonly assembly: Assembly;
  readonly node: GraphNode;
  readonly id: string;
}

interface InputWriting {
  readonly assembly: Assembly;
  readonly node: GraphNode;
  readonly operation: SuggestionOperation;
}

function literalExpression(type: string, value: string): string {
  const bare = type === 'number' || type === 'checkbox';
  return bare ? value : JSON.stringify(value);
}

/**
 * A expressão da entrada, igual à que o serviço conferiu: no texto, os trechos e os dados unidos; nos outros tipos, o
 * valor fixo ou um dado só. `undefined` quando um dado citado não existe.
 */
function inputExpressionOf({
  assembly,
  node,
  operation,
}: InputWriting): string | undefined {
  const { key, value } = operation;
  const { activities } = assembly.sources;
  const type = activities?.inputType(node.data.activityType, key) ?? 'text';
  const pieces = citedPieces(value);
  if (pieces.every((piece) => piece.kind === 'literal')) {
    return literalExpression(type, value);
  }
  const written: string[] = [];
  for (const piece of pieces) {
    if (piece.kind === 'literal') {
      written.push(JSON.stringify(piece.text));
      continue;
    }
    const data = readData({ assembly, ...piece });
    if (data === undefined) {
      return undefined;
    }
    const path = `${STEPS_ROOT}.${data.stepKey}.${data.name}`;
    written.push(type === 'text' ? `string(${path})` : path);
  }
  return written.join(' + ');
}

function fillInput({ assembly, node, operation }: InputWriting): void {
  const expression = inputExpressionOf({ assembly, node, operation });
  if (expression === undefined) {
    return;
  }
  const graph = setActivityInput({
    graph: { nodes: assembly.nodes, edges: assembly.edges },
    nodeId: node.id,
    key: operation.key,
    expression,
    createId: () =>
      identityFor({ assembly, key: `input:${node.id}/${operation.key}` }),
  });
  assembly.nodes = [...graph.nodes];
}

function chooseActivity({ assembly, node, id }: ActivityChoice): GraphNode {
  if (node.data.activityType === id) {
    return node;
  }
  const patch = activityPatch({ assembly, node, id });
  const changed = { ...node, data: { ...node.data, ...patch } };
  replaceNode({ assembly, node: changed });
  return changed;
}

/** A atividade de cada bloco e, depois dela, as entradas; a conexão que falta vira pendência da pessoa. */
export function applyActivities({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    const { type, nodeId, value } = operation;
    const node =
      type === 'setActivity' ? findNode({ assembly, nodeId }) : undefined;
    if (node === undefined) {
      continue;
    }
    const { data } = chooseActivity({ assembly, node, id: value });
    if (data.connectionId === undefined) {
      assembly.pending.push({
        kind: 'connection',
        ref: { nodeId },
        text: data.label,
      });
    }
  }
  for (const { operation } of steps) {
    const node =
      operation.type === 'setActivityInput'
        ? findNode({ assembly, nodeId: operation.nodeId })
        : undefined;
    if (node !== undefined) {
      fillInput({ assembly, node, operation });
    }
  }
}
