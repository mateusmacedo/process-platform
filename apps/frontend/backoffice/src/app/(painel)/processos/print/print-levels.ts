import type { StepStates } from '@/shared/process/step-marks';
import { blockName, kindOf } from '../model/block-specs';
import type { Graph } from '../model/blocks';
import type { Lane, ProcessDocument } from '../model/document';
import { type ExceptionLink, exceptionLinks } from '../model/exceptions';
import type { ProcessPath } from '../model/subprocess';
import {
  type EdgeDisplay,
  edgeDisplays,
  type ProcessGraph,
  toProcessGraph,
} from '../process-graph';
import { levelKey } from '../viewer/run-arrangement';
import {
  levelProgress,
  levelScope,
  nodeMarks,
  takenEdgeIds,
} from '../viewer/run-marks';
import type { LevelMarks } from '../viewer/run-marks-context';

/** Um nível do processo pronto para desenhar: o processo principal ou o desenho de um subprocesso. */
export interface PrintLevel {
  readonly key: string;
  readonly name: string;
  readonly graph: ProcessGraph;
  readonly lanes: readonly Lane[];
  readonly marks: LevelMarks;
  readonly displays: ReadonlyMap<string, EdgeDisplay>;
  readonly links: ReadonlyMap<string, ExceptionLink>;
}

const ROOT_NAME = 'Processo principal';

const NO_LANES: readonly Lane[] = [];

/** O desenho sem execução: nenhum bloco e nenhuma ligação ganham marca. */
const NOT_RUNNING: StepStates = { states: new Map(), takenExits: new Set() };

interface LevelParams {
  readonly path: ProcessPath;
  readonly name: string;
  readonly drawing: Graph;
  readonly lanes: readonly Lane[];
  readonly run: StepStates;
}

function levelOf(params: LevelParams): PrintLevel {
  const { path, name, drawing, lanes, run } = params;
  const graph = toProcessGraph(drawing);
  const scope = levelScope(path);
  const { states, takenExits, progress = new Map() } = run;
  const levelRun = { graph, scope, states, takenExits };
  return {
    key: levelKey(path),
    name,
    graph,
    lanes,
    marks: {
      nodes: nodeMarks(levelRun),
      takenEdges: takenEdgeIds(levelRun),
      progress: levelProgress({ graph, scope, progress }),
    },
    displays: edgeDisplays(graph),
    links: exceptionLinks(graph.nodes),
  };
}

/** Os níveis de dentro, na ordem do desenho; o subprocesso dentro de outro leva o nome dos dois. */
function innerLevels(outer: LevelParams): PrintLevel[] {
  const levels: PrintLevel[] = [];
  const isInner = outer.path.length > 0;
  for (const node of outer.drawing.nodes) {
    const drawing = node.data.process;
    if (kindOf(node) !== 'subprocess' || drawing === undefined) {
      continue;
    }
    const name = blockName(node);
    const inner: LevelParams = {
      path: [...outer.path, node.id],
      name: isInner ? `${outer.name} > ${name}` : name,
      drawing,
      lanes: NO_LANES,
      run: outer.run,
    };
    levels.push(levelOf(inner), ...innerLevels(inner));
  }
  return levels;
}

export interface PrintLevelsParams {
  readonly document: ProcessDocument;
  /** O que a execução diz de cada etapa; sem isso, o desenho sai sem marca. */
  readonly run?: StepStates;
}

/** Todos os níveis que se podem imprimir: o processo principal e o desenho de cada subprocesso. */
export function printLevels({
  document,
  run = NOT_RUNNING,
}: PrintLevelsParams): PrintLevel[] {
  const root: LevelParams = {
    path: [],
    name: ROOT_NAME,
    drawing: document.graph,
    lanes: document.lanes,
    run,
  };
  return [levelOf(root), ...innerLevels(root)];
}
