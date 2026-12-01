import { allPlaces } from '@/shared/process/engine-places';
import type { StepState } from '@/shared/process/engine-states';
import {
  type ProcessPlan,
  type StepRef,
  stepRefPath,
} from '@/shared/process/plan';
import type { ProcessRun, RunEvent } from '@/shared/process/run';
import { type DataEntry, runDataViews } from '@/shared/process/run-data-view';

import { blockName, kindOf, specOf } from '../model/blocks';
import { exceptionsOf, exceptionTriggerText } from '../model/exceptions';
import type { EdgeDisplay, ProcessGraph, ProcessNode } from '../process-graph';
import type { RunMark } from './run-marks';
import type { LevelMarks } from './run-marks-context';

/** Nome da etapa que ficou sem título. */
const UNNAMED_STEP = 'Etapa sem nome';

/** O que a execução tem a dizer sobre uma etapa do roteiro. */
export interface StepDetails {
  readonly stepRef: StepRef;
  readonly name: string;
  /** Sem estado, a execução ainda não chegou à etapa. */
  readonly state?: StepState;
  /** O que a etapa deixou para as seguintes. */
  readonly entries: readonly DataEntry[];
  /** Registros da trilha desta etapa, do mais antigo para o mais recente. */
  readonly events: readonly RunEvent[];
}

export interface StepDetailsParams {
  readonly plan: ProcessPlan;
  readonly run: ProcessRun;
  readonly states: ReadonlyMap<StepRef, StepState>;
}

/** Os detalhes de cada etapa do roteiro, inclusive as de dentro dos subprocessos, na ordem do roteiro. */
export function stepDetailsOf(
  params: StepDetailsParams,
): ReadonlyMap<StepRef, StepDetails> {
  const { plan, run, states } = params;
  const entriesByStep = new Map<StepRef, readonly DataEntry[]>();
  for (const view of runDataViews({ plan, data: run.data ?? {} })) {
    entriesByStep.set(view.stepRef, view.entries);
  }
  const eventsByStep = new Map<StepRef, RunEvent[]>();
  for (const event of run.log) {
    if (event.stepRef === undefined) {
      continue;
    }
    const events = eventsByStep.get(event.stepRef) ?? [];
    events.push(event);
    eventsByStep.set(event.stepRef, events);
  }
  const details = new Map<StepRef, StepDetails>();
  for (const place of allPlaces(plan)) {
    const { stepRef } = place;
    details.set(stepRef, {
      stepRef,
      name: place.step.label.trim() || UNNAMED_STEP,
      state: states.get(stepRef),
      entries: entriesByStep.get(stepRef) ?? [],
      events: eventsByStep.get(stepRef) ?? [],
    });
  }
  return details;
}

/** As etapas que a execução já tocou: as que têm estado, dado ou registro. São as do índice do painel. */
export function touchedSteps(
  details: ReadonlyMap<StepRef, StepDetails>,
): StepDetails[] {
  const touched: StepDetails[] = [];
  for (const step of details.values()) {
    const hasTrace = step.entries.length > 0 || step.events.length > 0;
    if (step.state !== undefined || hasTrace) {
      touched.push(step);
    }
  }
  return touched;
}

/** Onde a etapa fica no desenho: os subprocessos a abrir, de fora para dentro, e o bloco dela. */
export interface StepLocation {
  readonly path: readonly string[];
  readonly nodeId: string;
}

/** O endereço da etapa separado em caminho de subprocessos e bloco. */
export function locateStep(stepRef: StepRef): StepLocation {
  const ids = stepRefPath(stepRef);
  const nodeId = ids[ids.length - 1] ?? stepRef;
  return { path: ids.slice(0, -1), nodeId };
}

/** Um bloco ligado ao selecionado, com o que a ligação diz. */
export interface StepConnection {
  readonly edgeId: string;
  readonly nodeId: string;
  /** Nome do bloco do outro lado da ligação. */
  readonly name: string;
  /** Nome do ramo ou do desfecho; vazio na ligação simples. */
  readonly label: string;
  /** A execução já passou por esta ligação. */
  readonly taken: boolean;
}

/** Um bloco citado pelo painel, pelo que basta para nomeá-lo e selecioná-lo. */
export interface BlockRef {
  readonly nodeId: string;
  readonly name: string;
}

/** Uma exceção presa à etapa selecionada. */
export interface AttachedException extends BlockRef {
  /** O gatilho em poucas palavras, como "Tempo esgotado, após 3 dias". */
  readonly trigger: string;
  /** A execução desviou por esta exceção. */
  readonly raised: boolean;
  /** Nomes dos blocos para onde a exceção leva. */
  readonly leadsTo: readonly string[];
}

/** O bloco selecionado como o painel o mostra: quem é, em que estado está, de onde se chega nele e para onde vai. */
export interface BlockInfo {
  readonly nodeId: string;
  readonly name: string;
  readonly kindLabel: string;
  readonly mark?: RunMark;
  readonly incoming: readonly StepConnection[];
  readonly outgoing: readonly StepConnection[];
  /** Etapa a que o bloco está preso, quando ele é um Evento de exceção. */
  readonly owner?: BlockRef;
  /** Exceções presas ao bloco, da direita para a esquerda na borda dele. */
  readonly exceptions: readonly AttachedException[];
}

export interface BlockInfoParams {
  readonly level: ProcessGraph;
  readonly nodeId: string;
  readonly marks: LevelMarks;
  readonly displays: ReadonlyMap<string, EdgeDisplay>;
}

function connectionLabel(display: EdgeDisplay | undefined): string {
  if (display === undefined) {
    return '';
  }
  if (display.text !== '') {
    return display.text;
  }
  return display.meaning === 'next' ? '' : display.meaningText;
}

interface LevelNamesParams {
  readonly level: ProcessGraph;
  /** Nome de cada bloco do nível, pelo id. */
  readonly names: ReadonlyMap<string, string>;
}

interface AttachedParams extends LevelNamesParams {
  readonly ownerId: string;
  readonly marks: LevelMarks;
}

/** As exceções presas à etapa, com o gatilho, o desvio da execução e os blocos a que cada uma leva. */
function attachedExceptions(params: AttachedParams): AttachedException[] {
  const { level, names, ownerId, marks } = params;
  const exceptions: AttachedException[] = [];
  for (const exception of exceptionsOf({ nodes: level.nodes, ownerId })) {
    const leadsTo: string[] = [];
    for (const edge of level.edges) {
      if (edge.source === exception.id) {
        leadsTo.push(names.get(edge.target) ?? UNNAMED_STEP);
      }
    }
    exceptions.push({
      nodeId: exception.id,
      name: blockName(exception),
      trigger: exceptionTriggerText(exception),
      raised: marks.nodes.get(exception.id) === 'raised',
      leadsTo,
    });
  }
  return exceptions;
}

interface OwnerParams {
  readonly node: ProcessNode;
  readonly names: ReadonlyMap<string, string>;
}

/** A etapa a que o Evento de exceção está preso; outro tipo de bloco, e a exceção solta, não têm dona. */
function ownerOf({ node, names }: OwnerParams): BlockRef | undefined {
  if (kindOf(node) !== 'exception' || node.parentId === undefined) {
    return undefined;
  }
  const name = names.get(node.parentId);
  return name === undefined ? undefined : { nodeId: node.parentId, name };
}

/**
 * O bloco do nível com as ligações que chegam nele e as que saem dele, as exceções presas a ele e, se ele é uma
 * exceção, a etapa dona; `undefined` quando o bloco não existe mais.
 */
export function blockInfoOf(params: BlockInfoParams): BlockInfo | undefined {
  const { level, nodeId, marks, displays } = params;
  const node = level.nodes.find((candidate) => candidate.id === nodeId);
  if (node === undefined) {
    return undefined;
  }
  const names = new Map<string, string>();
  for (const candidate of level.nodes) {
    names.set(candidate.id, blockName(candidate));
  }
  const incoming: StepConnection[] = [];
  const outgoing: StepConnection[] = [];
  for (const edge of level.edges) {
    const isOut = edge.source === nodeId;
    const isIn = edge.target === nodeId;
    if (!isOut && !isIn) {
      continue;
    }
    const otherId = isOut ? edge.target : edge.source;
    const connection: StepConnection = {
      edgeId: edge.id,
      nodeId: otherId,
      name: names.get(otherId) ?? UNNAMED_STEP,
      label: connectionLabel(displays.get(edge.id)),
      taken: marks.takenEdges.has(edge.id),
    };
    if (isOut) {
      outgoing.push(connection);
    } else {
      incoming.push(connection);
    }
  }
  return {
    nodeId,
    name: blockName(node),
    kindLabel: specOf(kindOf(node)).label,
    mark: marks.nodes.get(nodeId),
    incoming,
    outgoing,
    owner: ownerOf({ node, names }),
    exceptions: attachedExceptions({ level, names, ownerId: nodeId, marks }),
  };
}
