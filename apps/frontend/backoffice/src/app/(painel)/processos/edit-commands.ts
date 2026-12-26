import { updateEdgeAnchor } from './model/anchored-edges';
import { createBlock } from './model/block-factory';
import type { Point } from './model/blocks';
import {
  type Clip,
  copySelection,
  duplicateSelection,
  pasteClip,
} from './model/clipboard';
import { withSuggestedPair } from './model/composite';
import {
  addBranch,
  deleteSelection,
  removeBranch,
  renameBranch,
  setDefaultBranch,
  unselected,
  updateBlockData,
  updateBranch,
  updateEdgeLabel,
} from './model/editing';
import type { LibraryChoice } from './model/library-blocks';
import type { ProcessEdge, ProcessGraph, ProcessNode } from './process-graph';
import type { UpdateEdgeAnchorChange } from './properties/edge-anchor-fields';
import type {
  RemoveBranchChange,
  RenameBranchChange,
  SetDefaultBranchChange,
  UpdateBlockChange,
  UpdateBranchChange,
  UpdateEdgeLabelChange,
} from './properties/panel-commands';
import type { GraphChange } from './use-document-history';

const EMPTY_GRAPH: ProcessGraph = { nodes: [], edges: [] };

function clearedGraph(current: ProcessGraph): ProcessGraph {
  const isEmpty = current.nodes.length === 0 && current.edges.length === 0;
  if (isEmpty) {
    return current;
  }
  return EMPTY_GRAPH;
}

export interface AddBlockParams {
  readonly kind: LibraryChoice;
  readonly position: Point;
}

/** Trecho copiado, guardado entre renders; colar funciona em qualquer nível do processo. */
export interface ClipboardRef {
  current: Clip<ProcessNode, ProcessEdge> | null;
}

export interface EditCommandsParams {
  readonly change: (change: GraphChange) => void;
  readonly createId: () => string;
  readonly graph: ProcessGraph;
  readonly clipboard: ClipboardRef;
}

// NOTE: a chave junta no desfazer as mudanças seguidas do mesmo tipo; sem chave, o passo fica sozinho.
function blockKey({
  nodeId,
  patch,
  typing,
}: Readonly<UpdateBlockChange>): string | undefined {
  if (typing === null) {
    return undefined;
  }
  const fields = Object.keys(patch).join(',');
  const suffix = typing === undefined ? '' : `:${typing}`;
  return `block:${nodeId}:${fields}${suffix}`;
}

/**
 * Comandos de edição que a barra, a biblioteca e o painel chamam. Cada um vira um passo do histórico; a `key` junta a
 * digitação seguida no mesmo campo num passo só.
 *
 * NOTE: ao adicionar um bloco, a sincronização nova já aponta para a abertura quando só existe uma sem par.
 */
export function createEditCommands({
  change,
  createId,
  graph,
  clipboard,
}: Readonly<EditCommandsParams>) {
  function addBlock({ kind, position }: Readonly<AddBlockParams>) {
    const created: ProcessNode = createBlock({ kind, position, createId });
    change({
      update: (current) => {
        const paired = withSuggestedPair({ graph: current, block: created });
        const block: ProcessNode = { ...paired, selected: true };
        return {
          nodes: [...unselected(current.nodes), block],
          edges: unselected(current.edges),
        };
      },
    });
  }

  function updateBlock({ nodeId, patch, typing }: Readonly<UpdateBlockChange>) {
    change({
      update: (current) => updateBlockData({ graph: current, nodeId, patch }),
      key: blockKey({ nodeId, patch, typing }),
    });
  }

  function updateConnectionLabel({
    edgeId,
    label,
  }: Readonly<UpdateEdgeLabelChange>) {
    change({
      update: (current) => updateEdgeLabel({ graph: current, edgeId, label }),
      key: `edge:${edgeId}:label`,
    });
  }

  function updateConnectionAnchor({
    edgeId,
    end,
    anchor,
    discrete,
  }: Readonly<UpdateEdgeAnchorChange>) {
    change({
      update: (current) =>
        updateEdgeAnchor({ graph: current, edgeId, end, anchor }),
      key: discrete ? undefined : `edge:${edgeId}:anchor:${end}`,
    });
  }

  function deleteSelected() {
    change({ update: deleteSelection });
  }

  function duplicateSelected() {
    change({
      update: (current) => duplicateSelection({ graph: current, createId }),
    });
  }

  function clear() {
    change({ update: clearedGraph });
  }

  function copySelected() {
    const clip = copySelection(graph);
    if (clip !== null) {
      clipboard.current = clip;
    }
  }

  function paste() {
    const clip = clipboard.current;
    if (clip === null) {
      return;
    }
    change({
      update: (current) => pasteClip({ graph: current, clip, createId }),
    });
  }

  return {
    addBlock,
    updateBlock,
    updateEdgeLabel: updateConnectionLabel,
    updateEdgeAnchor: updateConnectionAnchor,
    deleteSelected,
    duplicateSelected,
    clear,
    copySelected,
    paste,
  };
}

export interface BranchCommandsParams {
  readonly change: (change: GraphChange) => void;
  readonly createId: () => string;
}

/** Ramos de decisões e aberturas: criar, renomear e remover, cada um como um passo do histórico. */
export function createBranchCommands({
  change,
  createId,
}: Readonly<BranchCommandsParams>) {
  function addDecisionBranch(nodeId: string) {
    change({
      update: (current) => addBranch({ graph: current, nodeId, createId }),
    });
  }

  function renameDecisionBranch({
    nodeId,
    branchId,
    label,
  }: Readonly<RenameBranchChange>) {
    change({
      update: (current) =>
        renameBranch({ graph: current, nodeId, branchId, label }),
      key: `branch:${nodeId}:${branchId}`,
    });
  }

  function removeDecisionBranch({
    nodeId,
    branchId,
  }: Readonly<RemoveBranchChange>) {
    change({
      update: (current) => removeBranch({ graph: current, nodeId, branchId }),
    });
  }

  function updateDecisionBranch({
    nodeId,
    branchId,
    patch,
  }: Readonly<UpdateBranchChange>) {
    const fields = Object.keys(patch).join(',');
    change({
      update: (current) =>
        updateBranch({ graph: current, nodeId, branchId, patch }),
      key: `branch:${nodeId}:${branchId}:${fields}`,
    });
  }

  function chooseDefaultBranch({
    nodeId,
    branchId,
  }: Readonly<SetDefaultBranchChange>) {
    change({
      update: (current) =>
        setDefaultBranch({ graph: current, nodeId, branchId }),
    });
  }

  return {
    addBranch: addDecisionBranch,
    updateBranch: updateDecisionBranch,
    setDefaultBranch: chooseDefaultBranch,
    renameBranch: renameDecisionBranch,
    removeBranch: removeDecisionBranch,
  };
}
