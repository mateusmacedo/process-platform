import type { RunData, TimelineEntry } from '@/shared/api/run-contract';
import { timelineText } from '@/shared/process/timeline-text';

import {
  type BoardLane,
  type CardCapacityWait,
  type CardRunRef,
  laneCardCount,
} from '../model/board';

/** Em que situação o processo do card está, pelo que o `board` e o `run` dizem. */
export type RunSituationKind =
  | 'saved'
  | 'start-pending'
  | 'waiting-decision'
  | 'running'
  | 'paused'
  | 'cancelling'
  | 'failed'
  | 'ended'
  | 'capacity-waiting'
  | 'capacity-expired';

/** A última mudança do processo: quando e o que foi. */
export interface LastChange {
  readonly at: string;
  readonly text: string;
}

/** Os instantes da espera por vaga: a chegada à fila e o prazo (ISO 8601). */
export interface CapacityWaitMoments {
  readonly since: string;
  readonly deadline: string;
}

/** A situação do processo do card, com a causa, a última mudança e o que fazer agora. */
export interface RunSituation {
  readonly kind: RunSituationKind;
  readonly title: string;
  readonly cause: string;
  readonly lastChange?: LastChange;
  readonly nextAction: string;
  /** Só na espera por vaga. */
  readonly capacityWait?: CapacityWaitMoments;
}

export interface RunSituationParams {
  /** A execução reservada no card, como o `board` a guarda. */
  readonly reserved?: CardRunRef;
  /** A execução mostrada: a da reserva ou, sem reserva, a última do card; `null` quando não há nenhuma. */
  readonly run: RunData | null;
  /** O fato mais recente da linha do tempo da execução mostrada. */
  readonly latest?: TimelineEntry;
  /** Se quem vê pode decidir a etapa (`tasks:complete`). */
  readonly canDecide: boolean;
  /**
   * Se quem vê responde por alguma etapa que espera uma pessoa (a pessoa dela, o papel dela ou qualquer membro); sem
   * ele, vale a permissão.
   */
  readonly respondsToStep?: boolean;
  /** A espera do card por vaga na coluna do marco, como o `board` a guarda. */
  readonly capacityWait?: CardCapacityWait;
  /** As colunas do quadro, que dão o nome, a ocupação e o limite da coluna da espera. */
  readonly lanes?: readonly BoardLane[];
  /** Se quem vê pode tentar de novo a espera vencida (`boards:update`). */
  readonly canRetryWait?: boolean;
}

const OTHERS_DECIDE =
  'A etapa é de outra pessoa ou de um papel que você não tem: quem responde por ela decide.';

/** O que a pessoa faz com a etapa que espera uma decisão, pela permissão e por quem responde por ela. */
function waitingAction(params: RunSituationParams): string {
  if (!params.canDecide) {
    return 'Quem pode decidir tarefas neste espaço decide a etapa.';
  }
  if (params.respondsToStep === false) {
    return OTHERS_DECIDE;
  }
  return 'Decida a etapa, ou entregue-a a um cartão filho.';
}

function lastChangeOf(
  latest: TimelineEntry | undefined,
): LastChange | undefined {
  if (latest === undefined) {
    return undefined;
  }
  return { at: latest.occurredAt, text: timelineText(latest) };
}

function savedSituation(): RunSituation {
  return {
    kind: 'saved',
    title: 'Movimento salvo',
    cause: 'Nenhum processo está em curso neste cartão.',
    nextAction:
      'Para começar um processo, leve o cartão à coluna de início de um vínculo ou inicie um processo aqui.',
  };
}

function pendingSituation(): RunSituation {
  return {
    kind: 'start-pending',
    title: 'Início do processo pendente',
    cause:
      'O movimento foi salvo e o quadro pediu o início do processo, que ainda não chegou ao serviço de execuções.',
    nextAction:
      'Aguarde: a seção lê de novo ao voltar para a aba. Se o início demorar, use "Ler de novo".',
  };
}

function endedSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  const closing = run.closing;
  const lastChange = closing
    ? { at: closing.closedAt, text: timelineTextOfClosing(run) }
    : lastChangeOf(params.latest);
  if (closing?.cause === 'failed') {
    return {
      kind: 'failed',
      title: 'Falha ao executar',
      cause: closing.reason ?? 'O processo parou por uma falha.',
      lastChange,
      nextAction:
        'Confira o vínculo e a versão do processo e inicie o processo de novo.',
    };
  }
  return {
    kind: 'ended',
    title: 'Movimento salvo',
    cause: timelineTextOfClosing(run),
    lastChange,
    nextAction:
      'Nenhum processo em curso. Inicie outro aqui ou pela coluna de início de um vínculo.',
  };
}

function timelineTextOfClosing(run: RunData): string {
  const closing = run.closing;
  if (closing === null) {
    return 'O processo terminou.';
  }
  if (closing.cause === 'cancelled') {
    return closing.reason
      ? `O processo foi cancelado: ${closing.reason}`
      : 'O processo foi cancelado.';
  }
  const label = closing.outcome?.label;
  return label ? `O processo terminou: ${label}.` : 'O processo terminou.';
}

function waitingSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  const decidesHere = params.canDecide && params.respondsToStep !== false;
  return {
    kind: 'waiting-decision',
    title: decidesHere ? 'Aguardando sua decisão' : 'Aguardando decisão',
    cause: waitingCause(run),
    lastChange: lastChangeOf(params.latest),
    nextAction: waitingAction(params),
  };
}

/**
 * Quem a execução espera, sem repetir a etapa que tem várias tarefas abertas (os itens de um "Para cada").
 */
function waitingCause(run: RunData): string {
  const names: string[] = [];
  for (const activation of run.activations) {
    const name = `"${activation.stepName}"`;
    if (activation.waiting === 'person' && !names.includes(name)) {
      names.push(name);
    }
  }
  if (names.length === 1) {
    return `A etapa ${names[0]} espera uma pessoa decidir.`;
  }
  const last = names.at(-1);
  const others = names.slice(0, -1).join(', ');
  return `As etapas ${others} e ${last} esperam uma pessoa decidir.`;
}

interface WaitColumnParams {
  readonly wait: CardCapacityWait;
  readonly lanes: readonly BoardLane[];
}

/** A coluna da espera pelo nome, com a ocupação e o limite que a tela conhece: `a coluna "Em análise" (3 de 3 cartões)`. */
function waitColumnPhrase({ wait, lanes }: WaitColumnParams): string {
  const lane = lanes.find((candidate) => candidate.id === wait.columnId);
  if (lane === undefined) {
    return 'a coluna do marco';
  }
  const named = `a coluna "${lane.title}"`;
  if (lane.wipLimit === undefined) {
    return named;
  }
  const cards = lane.wipLimit === 1 ? 'cartão' : 'cartões';
  return `${named} (${laneCardCount(lane)} de ${lane.wipLimit} ${cards})`;
}

function expiredAction(params: RunSituationParams): string {
  if (!params.canRetryWait) {
    return 'Quem pode alterar o quadro tenta de novo a espera; enquanto isso, o processo segue parado no marco.';
  }
  return 'Abra uma vaga ou aumente o limite da coluna e use "Tentar de novo": a espera volta ao fim da fila, com prazo novo.';
}

/** A espera do card por vaga na coluna do marco, ou o prazo dela vencido sem vaga. */
function capacitySituation(
  params: RunSituationParams,
  wait: CardCapacityWait,
): RunSituation {
  const column = waitColumnPhrase({ wait, lanes: params.lanes ?? [] });
  const moments = { since: wait.since, deadline: wait.deadline };
  const lastChange = lastChangeOf(params.latest);
  if (wait.state === 'expired') {
    return {
      kind: 'capacity-expired',
      title: 'Vaga não abriu no prazo',
      cause: `O prazo venceu e ${column} continuou cheia: o cartão não chegou ao marco "${wait.milestone}", e o processo segue parado nele.`,
      lastChange,
      nextAction: expiredAction(params),
      capacityWait: moments,
    };
  }
  return {
    kind: 'capacity-waiting',
    title: 'Aguardando vaga na coluna',
    cause: `O processo pediu ao quadro para levar o cartão ao marco "${wait.milestone}", e ${column} está cheia.`,
    lastChange,
    nextAction:
      'Aguarde: o cartão entra sozinho quando abrir uma vaga, na ordem de chegada. Mover ou arquivar um cartão da coluna, ou aumentar o limite, abre a vaga.',
    capacityWait: moments,
  };
}

function activeSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  const lastChange = lastChangeOf(params.latest);
  if (run.lifecycle === 'paused') {
    return {
      kind: 'paused',
      title: 'Processo pausado',
      cause: 'Alguém pausou o processo: as etapas não aceitam decisão.',
      lastChange,
      nextAction: 'Retome o processo para as etapas andarem.',
    };
  }
  if (run.lifecycle === 'cancelling') {
    return {
      kind: 'cancelling',
      title: 'Cancelamento pedido',
      cause: 'O cancelamento foi pedido e está a caminho do motor.',
      lastChange,
      nextAction: 'Aguarde: a seção lê de novo ao voltar para a aba.',
    };
  }
  const wait = params.capacityWait;
  if (wait?.runId === run.runId) {
    return capacitySituation(params, wait);
  }
  if (run.activations.some((item) => item.waiting === 'person')) {
    return waitingSituation(params, run);
  }
  const milestone = run.activations.find(
    (item) => item.waiting === 'milestone',
  );
  return {
    kind: 'running',
    title: 'Processo em andamento',
    cause: milestone?.milestone
      ? `O processo pediu ao quadro para levar o cartão ao marco "${milestone.milestone}".`
      : 'O processo está seguindo para a próxima etapa.',
    lastChange,
    nextAction: 'Aguarde: a seção lê de novo ao voltar para a aba.',
  };
}

/** A situação do processo do card, com a causa, a última mudança e a próxima ação. */
export function runSituation(params: RunSituationParams): RunSituation {
  const { reserved, run } = params;
  if (run === null) {
    return reserved ? pendingSituation() : savedSituation();
  }
  if (run.lifecycle === 'closed') {
    return endedSituation(params, run);
  }
  return activeSituation(params, run);
}
