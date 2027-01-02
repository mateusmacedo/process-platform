import { INPUT_HANDLE } from '../../model/blocks';
import { stepKeys } from '../../model/data-catalog';
import { findEdge } from './materialize-blocks';
import {
  type Assembly,
  type AssemblyStage,
  findNode,
  replaceNode,
} from './materialize-state';

type Keys = ReadonlyMap<string, string>;

export function renameBlocks({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    const { type, nodeId, label } = operation;
    const node =
      type === 'renameStep' ? findNode({ assembly, nodeId }) : undefined;
    if (node !== undefined) {
      replaceNode({
        assembly,
        node: { ...node, data: { ...node.data, label } },
      });
    }
  }
}

function disconnectBlocks({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    if (operation.type !== 'disconnect') {
      continue;
    }
    const gone = findEdge({ assembly, edgeId: operation.edgeId });
    assembly.edges = assembly.edges.filter((edge) => edge !== gone);
  }
}

function reconnectBlocks({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    if (operation.type !== 'reconnect') {
      continue;
    }
    const moved = findEdge({ assembly, edgeId: operation.edgeId });
    const target = findNode({ assembly, nodeId: operation.targetId });
    if (moved === undefined || target === undefined) {
      continue;
    }
    assembly.edges = assembly.edges.map((edge) =>
      edge === moved
        ? { ...edge, target: target.id, targetHandle: INPUT_HANDLE }
        : edge,
    );
  }
}

function removeBlocks({ assembly, steps }: AssemblyStage): void {
  const gone = new Set<string>();
  for (const { operation } of steps) {
    const { type, nodeId } = operation;
    const node =
      type === 'removeStep' ? findNode({ assembly, nodeId }) : undefined;
    if (node !== undefined) {
      gone.add(node.id);
    }
  }
  if (gone.size === 0) {
    return;
  }
  for (const node of assembly.nodes) {
    if (node.parentId !== undefined && gone.has(node.parentId)) {
      gone.add(node.id);
    }
  }
  assembly.nodes = assembly.nodes.filter((node) => !gone.has(node.id));
  assembly.edges = assembly.edges.filter(
    (edge) => !gone.has(edge.source) && !gone.has(edge.target),
  );
}

interface KeptKeys {
  readonly assembly: Assembly;
  readonly before: Keys;
}

/**
 * Grava a chave que o bloco já tinha quando a proposta a mudaria.
 *
 * WHY: sem chave escrita, ela sai do nome do bloco; trocar o nome, ou tirar um de dois blocos com o mesmo nome, faria as
 * condições lerem um dado que não existe ou o de outro bloco.
 */
function keepStepKeys({ assembly, before }: KeptKeys): void {
  const after = stepKeys({ nodes: assembly.nodes, edges: assembly.edges });
  for (const node of [...assembly.nodes]) {
    const key = before.get(node.id);
    if (key !== undefined && key !== after.get(node.id)) {
      replaceNode({ assembly, node: { ...node, data: { ...node.data, key } } });
    }
  }
}

/**
 * Troca nomes, solta, religa e remove, nesta ordem.
 *
 * WHY: é a ordem em que o serviço conferiu a proposta, e as ligações novas vêm depois, nas saídas que ficaram livres.
 */
export function replaceWhatExists({ assembly, steps }: AssemblyStage): void {
  const before = stepKeys({ nodes: assembly.nodes, edges: assembly.edges });
  renameBlocks({ assembly, steps });
  disconnectBlocks({ assembly, steps });
  reconnectBlocks({ assembly, steps });
  removeBlocks({ assembly, steps });
  keepStepKeys({ assembly, before });
}
