import type { Lane } from '../model/document';
import type { ProcessPath } from '../model/subprocess';
import type { ProcessNode } from '../process-graph';

/** Como um nível está nesta tela: os blocos com a posição e a seleção de quem olha, e as raias na largura deles. */
export interface Arrangement {
  readonly nodes: readonly ProcessNode[];
  readonly lanes: readonly Lane[];
}

export function levelKey(path: ProcessPath): string {
  return path.join('/');
}

interface RearrangedParams {
  readonly drawn: readonly ProcessNode[];
  readonly nodes: readonly ProcessNode[];
}

/** Diz se algum bloco saiu do lugar que tem no desenho da versão. */
export function isRearranged({ drawn, nodes }: RearrangedParams): boolean {
  const positions = new Map(drawn.map((node) => [node.id, node.position]));
  for (const node of nodes) {
    const position = positions.get(node.id);
    const moved =
      position !== undefined &&
      (position.x !== node.position.x || position.y !== node.position.y);
    if (moved) {
      return true;
    }
  }
  return false;
}

interface SelectedParams {
  readonly nodes: readonly ProcessNode[];
  readonly nodeId: string | null;
}

/** Os blocos com só o `nodeId` selecionado; `null` tira a seleção. */
export function withSelected({ nodes, nodeId }: SelectedParams): ProcessNode[] {
  return nodes.map((node) => ({ ...node, selected: node.id === nodeId }));
}

export interface ArrangeParams {
  readonly key: string;
  /** O nível como está no desenho: é de onde a arrumação parte na primeira vez. */
  readonly drawn: Arrangement;
  readonly update: (current: Arrangement) => Arrangement;
}
