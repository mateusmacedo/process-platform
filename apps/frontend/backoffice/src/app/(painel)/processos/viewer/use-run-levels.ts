import type { NodeChangeset } from '@xyflow/react';
import { useMemo, useState } from 'react';

import {
  type StepProgress,
  type StepStates,
  stepRefOf,
} from '@/shared/process/step-marks';
import type { LaneResize } from '../lanes-layer';
import { autoLayout } from '../model/auto-layout';
import type { Graph } from '../model/blocks';
import {
  DOCUMENT_VERSION,
  type Lane,
  type ProcessDocument,
  resizeLane,
} from '../model/document';
import { graphAt, type ProcessPath, pathCrumbs } from '../model/subprocess';
import {
  edgeDisplays,
  type ProcessNode,
  toProcessGraph,
} from '../process-graph';
import {
  type Arrangement,
  type ArrangeParams,
  isRearranged,
  levelKey,
  withSelected,
} from './run-arrangement';
import type { FocusRequest } from './run-canvas';
import {
  levelProgress,
  levelScope,
  nodeMarks,
  takenEdgeIds,
} from './run-marks';
import {
  blockInfoOf,
  locateStep,
  type StepDetails,
  touchedSteps,
} from './step-details';

const EMPTY_GRAPH: Graph = { nodes: [], edges: [] };
const NO_LANES: readonly Lane[] = [];
const NO_PROGRESS: ReadonlyMap<string, StepProgress> = new Map();

export interface RunLevelsInput extends StepStates {
  readonly document: ProcessDocument;
  readonly details: ReadonlyMap<string, StepDetails>;
}

/**
 * WHY: o caminho que vale é o que a trilha confirma; se o desenho mudar com um subprocesso aberto, o diagrama volta ao
 * último nível que ainda existe em vez de mostrar um nível que sumiu.
 *
 * NOTE: `openStep` leva à etapa pedida no painel: abre o nível dela, seleciona o bloco e traz a tela até ele.
 *
 * NOTE: ao mudar a largura de uma raia nesta tela (`resizeLaneOnScreen`), os blocos das colunas à direita a acompanham,
 * como no editor.
 *
 * WHY: o pedido de enquadrar é do nível em que foi feito; noutro nível o bloco dele não existe.
 *
 * WHY: cada nível é um diagrama novo; remontar faz o React Flow enquadrar o nível aberto.
 */
export function useRunLevels({
  document,
  states,
  takenExits,
  progress = NO_PROGRESS,
  details,
}: Readonly<RunLevelsInput>) {
  const [openPath, setOpenPath] = useState<ProcessPath>([]);
  const [arrangements, setArrangements] = useState<
    ReadonlyMap<string, Arrangement>
  >(() => new Map());
  const [focus, setFocus] = useState<FocusRequest | null>(null);
  const root = document.graph;
  const crumbs = useMemo(
    () => pathCrumbs({ root, path: openPath }),
    [root, openPath],
  );
  const path = useMemo(() => crumbs.map((crumb) => crumb.nodeId), [crumbs]);
  const level = useMemo(
    () => toProcessGraph(graphAt({ root, path }) ?? EMPTY_GRAPH),
    [root, path],
  );
  const marks = useMemo(() => {
    const levelRun = {
      graph: level,
      scope: levelScope(path),
      states,
      takenExits,
    };
    return {
      nodes: nodeMarks(levelRun),
      takenEdges: takenEdgeIds(levelRun),
      progress: levelProgress({ ...levelRun, progress }),
    };
  }, [level, path, states, takenExits, progress]);
  const displays = useMemo(() => edgeDisplays(level), [level]);
  const touched = useMemo(() => touchedSteps(details), [details]);

  const key = levelKey(path);
  const drawn: Arrangement = {
    nodes: level.nodes,
    lanes: path.length === 0 ? document.lanes : NO_LANES,
  };
  const arrangement = arrangements.get(key) ?? drawn;
  const selectedId =
    arrangement.nodes.find((node) => node.selected)?.id ?? null;
  const block =
    selectedId === null
      ? null
      : (blockInfoOf({
          level,
          nodeId: selectedId,
          marks,
          displays,
          declarations: document.declarations,
        }) ?? null);
  const selectedRef =
    selectedId === null
      ? undefined
      : stepRefOf({ scope: levelScope(path), id: selectedId });
  const rearranged =
    arrangement.lanes !== drawn.lanes ||
    isRearranged({ drawn: drawn.nodes, nodes: arrangement.nodes });

  function arrange(params: ArrangeParams) {
    setArrangements((all) => {
      const next = new Map(all);
      next.set(params.key, params.update(all.get(params.key) ?? params.drawn));
      return next;
    });
  }

  function askFocus(nodeId?: string) {
    setFocus((current) => ({ nodeId, tick: (current?.tick ?? 0) + 1 }));
  }

  function handleNodesChange(changes: NodeChangeset<ProcessNode>) {
    arrange({
      key,
      drawn,
      update: (current) => ({
        ...current,
        nodes: changes.applyTo([...current.nodes]),
      }),
    });
  }

  function selectBlock(nodeId: string | null) {
    arrange({
      key,
      drawn,
      update: (current) => ({
        ...current,
        nodes: withSelected({ nodes: current.nodes, nodeId }),
      }),
    });
    if (nodeId !== null) {
      askFocus(nodeId);
    }
  }

  function openStep(stepRef: string) {
    const location = locateStep(stepRef);
    const graph = graphAt({ root, path: location.path });
    if (!graph) {
      return;
    }
    const atRoot = location.path.length === 0;
    arrange({
      key: levelKey(location.path),
      drawn: {
        nodes: toProcessGraph(graph).nodes,
        lanes: atRoot ? document.lanes : NO_LANES,
      },
      update: (current) => ({
        ...current,
        nodes: withSelected({ nodes: current.nodes, nodeId: location.nodeId }),
      }),
    });
    setOpenPath(location.path);
    askFocus(location.nodeId);
  }

  function resizeLaneOnScreen({ laneId, width }: LaneResize) {
    arrange({
      key,
      drawn,
      update: (current) => {
        const resized = resizeLane({
          document: {
            version: DOCUMENT_VERSION,
            lanes: current.lanes,
            graph: { nodes: [...current.nodes], edges: level.edges },
          },
          laneId,
          width,
        });
        return { nodes: resized.graph.nodes, lanes: resized.lanes };
      },
    });
  }

  function organize() {
    arrange({
      key,
      drawn,
      update: (current) => {
        const result = autoLayout({
          graph: { nodes: [...current.nodes], edges: level.edges },
          lanes: current.lanes,
        });
        return { nodes: result.graph.nodes, lanes: result.lanes };
      },
    });
    askFocus();
  }

  function restore() {
    arrange({
      key,
      drawn,
      update: () => ({
        nodes: withSelected({ nodes: drawn.nodes, nodeId: selectedId }),
        lanes: drawn.lanes,
      }),
    });
    askFocus();
  }

  function openLevel(next: ProcessPath) {
    setFocus(null);
    setOpenPath(next);
  }

  return {
    crumbs,
    path,
    level,
    key,
    marks,
    arrangement,
    selectedId,
    focus,
    block,
    selectedRef,
    touched,
    rearranged,
    handleNodesChange,
    selectBlock,
    openStep,
    resizeLaneOnScreen,
    organize,
    restore,
    openLevel,
  };
}
