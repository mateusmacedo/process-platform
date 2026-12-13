'use client';

import '@xyflow/react/dist/style.css';

import { CButton } from '@coreui/react';
import type { NodeChangeset } from '@xyflow/react';
import { useMemo, useState } from 'react';

import { useSignalRegistration } from '@/shared/process/signal-registration';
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
import { parseDocument } from '../model/draft';
import { graphAt, type ProcessPath, pathCrumbs } from '../model/subprocess';
import {
  edgeDisplays,
  type ProcessNode,
  toProcessGraph,
} from '../process-graph';
import { SubprocessBreadcrumb } from '../subprocess-breadcrumb';
import { type FocusRequest, RunCanvas } from './run-canvas';
import { RunLegend } from './run-legend';
import {
  levelProgress,
  levelScope,
  nodeMarks,
  takenEdgeIds,
} from './run-marks';
import { RunStepPanel } from './run-step-panel';
import {
  blockInfoOf,
  locateStep,
  type StepDetails,
  touchedSteps,
} from './step-details';

const EMPTY_GRAPH: Graph = { nodes: [], edges: [] };
const NO_LANES: readonly Lane[] = [];
const NO_DETAILS: ReadonlyMap<string, StepDetails> = new Map();
const NO_PROGRESS: ReadonlyMap<string, StepProgress> = new Map();

/** Como um nível está nesta tela: os blocos com a posição e a seleção de quem olha, e as raias na largura deles. */
interface Arrangement {
  readonly nodes: readonly ProcessNode[];
  readonly lanes: readonly Lane[];
}

function levelKey(path: ProcessPath): string {
  return path.join('/');
}

interface RearrangedParams {
  readonly drawn: readonly ProcessNode[];
  readonly nodes: readonly ProcessNode[];
}

/** Diz se algum bloco saiu do lugar que tem no desenho da versão. */
function isRearranged({ drawn, nodes }: RearrangedParams): boolean {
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
function withSelected({ nodes, nodeId }: SelectedParams): ProcessNode[] {
  return nodes.map((node) => ({ ...node, selected: node.id === nodeId }));
}

interface ArrangeParams {
  readonly key: string;
  /** O nível como está no desenho: é de onde a arrumação parte na primeira vez. */
  readonly drawn: Arrangement;
  readonly update: (current: Arrangement) => Arrangement;
}

interface RunLevelsProps extends StepStates {
  readonly document: ProcessDocument;
  readonly details: ReadonlyMap<string, StepDetails>;
}

/**
 * O desenho já lido: a legenda, a trilha dos subprocessos abertos, o nível atual com as marcas da execução e o painel
 * do bloco selecionado. A arrumação de cada nível (blocos arrastados, raias redimensionadas, "Organizar") vale só
 * nesta tela.
 *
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
function RunLevels({
  document,
  states,
  takenExits,
  progress = NO_PROGRESS,
  details,
}: Readonly<RunLevelsProps>) {
  const onRegisterSignal = useSignalRegistration();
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
      : (blockInfoOf({ level, nodeId: selectedId, marks, displays }) ?? null);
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

  return (
    <div className="process-run-viewer">
      <RunLegend />
      <SubprocessBreadcrumb
        crumbs={crumbs}
        onOpenLevel={(depth) => openLevel(path.slice(0, depth))}
      />
      <div className="process-run-viewer__tools">
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          onClick={organize}
        >
          Organizar
        </CButton>
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          disabled={!rearranged}
          onClick={restore}
        >
          Voltar ao desenho
        </CButton>
        <span className="small text-body-secondary">
          Arrastar os blocos e as bordas das raias só arruma esta tela; o
          desenho publicado não muda.
        </span>
      </div>
      {level.nodes.length === 0 ? (
        <output className="d-block small text-body-secondary mb-2">
          Este nível do processo não tem blocos desenhados.
        </output>
      ) : null}
      <div className="process-run-viewer__body">
        <div className="process-run-viewer__canvas">
          <RunCanvas
            key={key}
            level={level}
            nodes={arrangement.nodes}
            lanes={arrangement.lanes}
            marks={marks}
            selectedId={selectedId}
            focus={focus}
            onNodesChange={handleNodesChange}
            onResizeLane={resizeLaneOnScreen}
            onOpenSubprocess={(nodeId) => openLevel([...path, nodeId])}
          />
        </div>
        <RunStepPanel
          block={block}
          details={selectedRef ? details.get(selectedRef) : undefined}
          touched={touched}
          onSelectBlock={selectBlock}
          onOpenStep={openStep}
          onClose={() => selectBlock(null)}
          onRegisterSignal={onRegisterSignal}
        />
      </div>
    </div>
  );
}

export interface ProcessRunViewerProps extends StepStates {
  /** Desenho da versão em execução, no texto em que o editor o publica. */
  readonly documentText: string;
  /** O que a execução guardou de cada etapa, para o painel do bloco selecionado; sem isso, o painel só situa o bloco. */
  readonly details?: ReadonlyMap<string, StepDetails>;
}

/**
 * Diagrama da execução: o desenho do processo com a etapa atual, as em espera, as concluídas e os caminhos percorridos
 * em destaque, a navegação para dentro dos subprocessos e o painel com os dados do bloco selecionado. Os blocos podem
 * ser arrastados e as raias redimensionadas para ler melhor, sem mudar a versão publicada. Desenho ilegível vira estado
 * de erro.
 *
 * WHY: a arrumação da tela é do desenho em que foi feita; outro desenho começa do que está publicado.
 */
export function ProcessRunViewer({
  documentText,
  states,
  takenExits,
  progress,
  details = NO_DETAILS,
}: Readonly<ProcessRunViewerProps>) {
  const reading = useMemo(() => parseDocument(documentText), [documentText]);
  if (reading === null) {
    return (
      <div role="alert" className="text-center py-5">
        <p className="mb-1">Não foi possível ler o desenho deste processo.</p>
        <p className="small text-body-secondary mb-0">
          O desenho desta versão, como o serviço o guardou, está ilegível.
        </p>
      </div>
    );
  }
  return (
    <RunLevels
      key={documentText}
      document={reading.document}
      states={states}
      takenExits={takenExits}
      progress={progress}
      details={details}
    />
  );
}
