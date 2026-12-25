import type { RunData } from '@/shared/api/run-contract';
import { childLinksOf } from '@/shared/process/child-wait';

import {
  type BoardLane,
  type CardCapacityWait,
  laneCardCount,
} from '../model/board';
import {
  lastChangeOf,
  type RunSituation,
  type RunSituationParams,
} from './run-situation-model';
import {
  activityCause,
  childCause,
  compensationCause,
  incidentCause,
  messageCause,
  nextMessageDueAt,
  nextSignalDueAt,
  nextTimerDueAt,
  signalCause,
  timerCause,
  waitingCause,
} from './step-waiting-text';

const OTHERS_DECIDE =
  'A etapa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte: quem responde por ela decide.';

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

/** A etapa que espera uma pessoa decidir. */
export function waitingSituation(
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

/** A etapa que espera um sinal, com o evento, o prazo e quem o registra. */
export function signalSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  return {
    kind: 'waiting-signal',
    title: 'Aguardando um sinal',
    cause: signalCause(run),
    lastChange: lastChangeOf(params.latest),
    nextAction: params.canSignal
      ? 'Registre o sinal na etapa quando o evento acontecer.'
      : 'Quem pode gerir execuções neste espaço registra o sinal da etapa.',
    signalDueAt: nextSignalDueAt(run),
  };
}

/** A etapa que espera uma mensagem, com o nome dela, o prazo e onde registrá-la à mão. */
export function messageSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  return {
    kind: 'waiting-message',
    title: 'Aguardando uma mensagem',
    cause: messageCause(run),
    lastChange: lastChangeOf(params.latest),
    nextAction: params.canSignal
      ? 'Aguarde: a etapa segue quando a mensagem chegar. Para registrá-la à mão, abra o diagrama da execução e selecione a etapa.'
      : 'Aguarde: a etapa segue quando a mensagem chegar.',
    messageDueAt: nextMessageDueAt(run),
  };
}

/** A etapa que espera o vencimento de um temporizador. */
export function timerSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  return {
    kind: 'waiting-timer',
    title: 'Aguardando o temporizador',
    cause: timerCause(run),
    lastChange: lastChangeOf(params.latest),
    nextAction:
      'Aguarde: a etapa segue sozinha quando o temporizador vencer. A seção lê de novo ao voltar para a aba.',
    timerDueAt: nextTimerDueAt(run),
  };
}

/**
 * O processo cancelado que ainda desfaz etapas já concluídas: as tarefas de compensação em aberto, que se concluem com a
 * execução em cancelamento, e o fechamento da execução quando a última termina.
 */
export function compensationSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  return {
    kind: 'compensating',
    title: 'Desfazendo etapas',
    cause: compensationCause(run),
    lastChange: lastChangeOf(params.latest),
    nextAction: params.canDecide
      ? 'Conclua cada tarefa "Desfazer" nas etapas abaixo ou em "Minhas tarefas": o processo fecha como cancelado quando a última terminar.'
      : 'Quem responde por cada tarefa "Desfazer" a conclui: o processo fecha como cancelado quando a última terminar.',
  };
}

/** A etapa que espera a execução filha terminar, com o caminho até cada filha que o serviço identificou. */
export function childSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  return {
    kind: 'waiting-child',
    title: 'Aguardando a execução filha',
    cause: childCause(run),
    lastChange: lastChangeOf(params.latest),
    nextAction:
      'Aguarde: a etapa segue quando a filha terminar. A seção lê de novo ao voltar para a aba.',
    childLinks: childLinksOf(run),
  };
}

/** A etapa que executa uma atividade automática: o processo segue sozinho quando ela termina ou abre uma intervenção. */
export function activitySituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  return {
    kind: 'running-activity',
    title: 'Executando uma atividade',
    cause: activityCause(run),
    lastChange: lastChangeOf(params.latest),
    nextAction:
      'Aguarde: a etapa segue sozinha quando a atividade terminar, ou abre uma intervenção se ela falhar. A seção lê de novo ao voltar para a aba.',
  };
}

/** A etapa que parou e espera uma pessoa resolver a intervenção, com a causa e o caminho para a tela dela. */
export function incidentSituation(
  params: RunSituationParams,
  run: RunData,
): RunSituation {
  const wait = params.capacityWait;
  return {
    kind: 'incident',
    title: 'Precisa de intervenção',
    cause: incidentCause(run, params.incidents ?? []),
    lastChange: lastChangeOf(params.latest),
    nextAction: params.canResolveIncident
      ? 'Resolva a intervenção na tela "Intervenções": repetir a etapa, pulá-la, confirmar o resultado ou reatribuir a tarefa.'
      : 'Quem pode gerir execuções neste espaço resolve a intervenção na tela "Intervenções".',
    capacityWait:
      wait?.runId === run.runId
        ? { since: wait.since, deadline: wait.deadline }
        : undefined,
  };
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
export function capacitySituation(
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
