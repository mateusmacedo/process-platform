import type { RunBoundary } from '@/shared/api/run-boundaries-contract';
import type { RunSignalSubscription } from '@/shared/api/run-signals-contract';
import type { ActivityWait } from '@/shared/process/activity-text';
import type { CollectionItem } from '@/shared/process/collection-item';
import type { IncidentWait } from '@/shared/process/incident-wait';
import type { MessageWait } from '@/shared/process/message-wait';
import type { SignalWait } from '@/shared/process/signal-wait';
import {
  type DataEntry,
  type RunEvent,
  type StepState,
  stepRefPath,
} from '@/shared/process/step-marks';

import { blockName, kindOf, specOf } from '../model/block-specs';
import type { Declarations } from '../model/declarations';
import { exceptionsOf, exceptionTriggerText } from '../model/exceptions';
import type { EdgeDisplay, ProcessGraph, ProcessNode } from '../process-graph';
import type { RunMark } from './run-marks';
import type { LevelMarks } from './run-marks-context';

/** Nome da etapa que ficou sem título. */
export const UNNAMED_STEP = 'Etapa sem nome';

/** A execução filha que a etapa de subprocesso espera: o caminho até ela e o estado dela, quando a tela já o leu. */
export interface StepChild {
  readonly childRunId?: string;
  /** O estado da filha em uma frase curta; sem ele, a tela ainda não leu a filha. */
  readonly stateText?: string;
}

/** A tarefa de compensação em curso que desfaz a etapa: o nome dela, como a tela o mostra. */
export interface StepCompensation {
  readonly activationId: string;
  readonly name: string;
}

/** Uma mensagem que a etapa espera e, quando os dados do processo a fazem casar, a quem mais ela chega. */
export interface StepMessageWait extends MessageWait {
  /** As outras esperas da execução que a mesma mensagem alcança; sem a lista, ela chega a uma espera só. */
  readonly alsoReaches?: readonly string[];
}

/** O que a execução tem a dizer sobre uma etapa do roteiro. */
export interface StepDetails {
  readonly stepRef: string;
  readonly name: string;
  /** Sem estado, a execução ainda não chegou à etapa. */
  readonly state?: StepState;
  /** O que a etapa deixou para as seguintes. */
  readonly entries: readonly DataEntry[];
  /** Registros da trilha desta etapa, do mais antigo para o mais recente. */
  readonly events: readonly RunEvent[];
  /** Os itens do "para cada" em curso na etapa, um por ativação; sem eles, nenhum. */
  readonly openItems?: readonly CollectionItem[];
  /** Os vencimentos (ISO 8601) dos temporizadores em curso na etapa, do mais próximo ao mais distante, sem repetir. */
  readonly timerDueAts?: readonly string[];
  /** Os eventos de borda da etapa que ainda podem disparar, na ordem do serviço; sem eles, nenhum. */
  readonly boundaries?: readonly RunBoundary[];
  /** As esperas por sinal em curso na etapa, na ordem das ativações; sem elas, nenhuma. */
  readonly signalWaits?: readonly SignalWait[];
  /** Os sinais que a etapa escuta, pela espera dela e pelas bordas, na ordem do serviço; sem eles, nenhum. */
  readonly signalSubscriptions?: readonly RunSignalSubscription[];
  /** As mensagens que a etapa espera, por ela mesma e pelas bordas, na ordem do serviço; sem elas, nenhuma. */
  readonly messageWaits?: readonly StepMessageWait[];
  /** As esperas por intervenção em curso na etapa, com o incidente quando a tela já o leu; sem elas, nenhuma. */
  readonly incidentWaits?: readonly IncidentWait[];
  /** As filhas que a etapa de subprocesso espera, uma por ativação; sem elas, nenhuma. */
  readonly childWaits?: readonly StepChild[];
  /** As atividades automáticas em execução na etapa, uma por ativação; sem elas, nenhuma. */
  readonly activityWaits?: readonly ActivityWait[];
  /** As compensações em curso que desfazem esta etapa concluída, na ordem das ativações; sem elas, nenhuma. */
  readonly compensations?: readonly StepCompensation[];
}

/** As etapas que a execução já tocou: as que têm estado, dado ou registro. São as do índice do painel. */
export function touchedSteps(
  details: ReadonlyMap<string, StepDetails>,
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
export function locateStep(stepRef: string): StepLocation {
  const ids = stepRefPath(stepRef);
  const nodeId = ids.at(-1) ?? stepRef;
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
  /** Etapa a que o bloco está preso, quando ele é um Evento de borda. */
  readonly owner?: BlockRef;
  /** Exceções presas ao bloco, da direita para a esquerda na borda dele. */
  readonly exceptions: readonly AttachedException[];
}

export interface BlockInfoParams {
  readonly level: ProcessGraph;
  readonly nodeId: string;
  readonly marks: LevelMarks;
  readonly displays: ReadonlyMap<string, EdgeDisplay>;
  /** De onde vêm os nomes dos erros capturados pelas exceções. */
  readonly declarations?: Declarations;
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
  readonly declarations: Declarations | undefined;
}

/** As exceções presas à etapa, com o gatilho, o desvio da execução e os blocos a que cada uma leva. */
function attachedExceptions(params: AttachedParams): AttachedException[] {
  const { level, names, ownerId, marks, declarations } = params;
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
      trigger: exceptionTriggerText({ data: exception.data, declarations }),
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

/** A etapa a que o Evento de borda está preso; outro tipo de bloco, e o evento solto, não têm dona. */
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
  const { level, nodeId, marks, displays, declarations } = params;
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
    exceptions: attachedExceptions({
      level,
      names,
      ownerId: nodeId,
      marks,
      declarations,
    }),
  };
}
