import type {
  ActivationWaiting,
  RunActivation,
  RunData,
} from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { isBoundaryClockCause } from '@/shared/process/boundary-incident-text';
import {
  compensationActivations,
  compensationName,
} from '@/shared/process/compensation';
import { incidentCauseText } from '@/shared/process/incident-text';
import {
  type IncidentWait,
  incidentWaitsOf,
} from '@/shared/process/incident-wait';
import { messageWaitsOf } from '@/shared/process/message-wait';

/** O fim da frase sobre as etapas, com uma etapa e com várias. */
interface StepsEnding {
  readonly one: string;
  readonly many: string;
}

interface StepsPhraseParams {
  readonly run: RunData;
  /** As esperas das ativações que entram na frase. */
  readonly waiting: readonly ActivationWaiting[];
  readonly ending: StepsEnding;
}

const TIMER_WAITING: readonly ActivationWaiting[] = ['time'];
const SIGNAL_WAITING: readonly ActivationWaiting[] = ['signal'];
const MESSAGE_WAITING: readonly ActivationWaiting[] = ['message'];
const INCIDENT_WAITING: readonly ActivationWaiting[] = ['incident'];
const CHILD_WAITING: readonly ActivationWaiting[] = ['child'];
const ACTIVITY_WAITING: readonly ActivationWaiting[] = ['activity'];

/**
 * A frase sobre as etapas que esperam, sem repetir a etapa que tem várias ativações (os itens de um "Para cada"):
 * `A etapa "X" espera ...` ou `As etapas "X", "Y" e "Z" esperam ...`.
 */
function stepsPhrase({ run, waiting, ending }: StepsPhraseParams): string {
  const names: string[] = [];
  for (const activation of run.activations) {
    const name = `"${activation.stepName}"`;
    if (waiting.includes(activation.waiting) && !names.includes(name)) {
      names.push(name);
    }
  }
  if (names.length === 1) {
    return `A etapa ${names[0]} ${ending.one}`;
  }
  const last = names.at(-1);
  const others = names.slice(0, -1).join(', ');
  return `As etapas ${others} e ${last} ${ending.many}`;
}

/** Quem a execução espera: as etapas que esperam uma pessoa decidir. */
export function waitingCause(run: RunData): string {
  return stepsPhrase({
    run,
    waiting: ['person'],
    ending: {
      one: 'espera uma pessoa decidir.',
      many: 'esperam uma pessoa decidir.',
    },
  });
}

function activationsWaiting(
  run: RunData,
  waiting: readonly ActivationWaiting[],
): RunActivation[] {
  return run.activations.filter((item) => waiting.includes(item.waiting));
}

/** O vencimento mais próximo entre as esperas; sem vencimento informado, nenhum. */
function nearestDueAt(
  activations: readonly RunActivation[],
): string | undefined {
  const dueAts: string[] = [];
  for (const activation of activations) {
    if (activation.dueAt !== undefined) {
      dueAts.push(activation.dueAt);
    }
  }
  dueAts.sort((left, right) => Date.parse(left) - Date.parse(right));
  return dueAts[0];
}

/** As etapas em curso que esperam o vencimento de um temporizador. */
export function timerActivations(run: RunData): RunActivation[] {
  return activationsWaiting(run, TIMER_WAITING);
}

/** A frase das etapas que esperam o temporizador. */
export function timerCause(run: RunData): string {
  return stepsPhrase({
    run,
    waiting: TIMER_WAITING,
    ending: { one: 'espera o temporizador.', many: 'esperam o temporizador.' },
  });
}

/** O vencimento mais próximo entre os temporizadores em curso; sem vencimento informado, nenhum. */
export function nextTimerDueAt(run: RunData): string | undefined {
  return nearestDueAt(timerActivations(run));
}

/** As etapas em curso que esperam um sinal. */
export function signalActivations(run: RunData): RunActivation[] {
  return activationsWaiting(run, SIGNAL_WAITING);
}

/** O evento que todas as etapas de sinal esperam; `undefined` quando elas esperam eventos diferentes ou algum nó não o define. */
function sharedEventName(run: RunData): string | undefined {
  const names = new Set<string | undefined>();
  for (const activation of signalActivations(run)) {
    names.add(activation.eventName);
  }
  const [only] = names;
  return names.size === 1 ? only : undefined;
}

/** A frase das etapas que esperam um sinal, com o nome do evento quando é um só. */
export function signalCause(run: RunData): string {
  const eventName = sharedEventName(run);
  if (eventName === undefined) {
    return stepsPhrase({
      run,
      waiting: SIGNAL_WAITING,
      ending: { one: 'espera um sinal.', many: 'esperam um sinal.' },
    });
  }
  return stepsPhrase({
    run,
    waiting: SIGNAL_WAITING,
    ending: {
      one: `espera o evento "${eventName}".`,
      many: `esperam o evento "${eventName}".`,
    },
  });
}

/** O prazo mais próximo entre as esperas por sinal; sem prazo nos nós, nenhum. */
export function nextSignalDueAt(run: RunData): string | undefined {
  return nearestDueAt(signalActivations(run));
}

/** As etapas em curso que esperam uma mensagem. */
export function messageActivations(run: RunData): RunActivation[] {
  return activationsWaiting(run, MESSAGE_WAITING);
}

/** A mensagem que as etapas esperam, quando é uma só; as das bordas não seguram a etapa e não contam. */
function sharedMessageName(run: RunData): string | undefined {
  const names = new Set<string>();
  for (const wait of messageWaitsOf(run)) {
    if (wait.exception === null) {
      names.add(wait.messageName);
    }
  }
  const [only] = names;
  return names.size === 1 ? only : undefined;
}

/** A frase das etapas que esperam uma mensagem, com o nome dela quando é uma só. */
export function messageCause(run: RunData): string {
  const name = sharedMessageName(run);
  const awaited = name === undefined ? 'uma mensagem' : `a mensagem "${name}"`;
  return stepsPhrase({
    run,
    waiting: MESSAGE_WAITING,
    ending: { one: `espera ${awaited}.`, many: `esperam ${awaited}.` },
  });
}

/** O prazo mais próximo entre as esperas por mensagem; sem prazo nos nós, nenhum. */
export function nextMessageDueAt(run: RunData): string | undefined {
  return nearestDueAt(messageActivations(run));
}

const STOPPED_ENDING: StepsEnding = {
  one: 'parou e espera uma pessoa resolver.',
  many: 'pararam e esperam uma pessoa resolver.',
};

const RUNNING_ENDING: StepsEnding = {
  one: 'espera uma pessoa resolver a intervenção.',
  many: 'esperam uma pessoa resolver a intervenção.',
};

/** Só a repetição de eventos de borda parou, e as etapas seguem abertas. */
function onlyClocksStopped(waits: readonly IncidentWait[]): boolean {
  return waits.every(
    ({ incident }) =>
      incident !== undefined && isBoundaryClockCause(incident.cause),
  );
}

/**
 * A frase das etapas paradas à espera de uma pessoa, com a causa de cada uma quando o incidente foi lido; sem ele, só a
 * frase geral.
 */
export function incidentCause(
  run: RunData,
  incidents: readonly IncidentData[],
): string {
  const waits = incidentWaitsOf(run, incidents);
  const phrase = stepsPhrase({
    run,
    waiting: INCIDENT_WAITING,
    ending: onlyClocksStopped(waits) ? RUNNING_ENDING : STOPPED_ENDING,
  });
  const causes: string[] = [];
  for (const wait of waits) {
    const text = wait.incident && incidentCauseText(wait.incident);
    if (text !== undefined && text !== '' && !causes.includes(text)) {
      causes.push(text);
    }
  }
  return [phrase, ...causes].join(' ');
}

/** A frase das etapas que esperam uma execução filha terminar. */
export function childCause(run: RunData): string {
  return stepsPhrase({
    run,
    waiting: CHILD_WAITING,
    ending: {
      one: 'espera a execução filha terminar.',
      many: 'esperam as execuções filhas terminarem.',
    },
  });
}

/** A frase das etapas que executam uma atividade automática. */
export function activityCause(run: RunData): string {
  return stepsPhrase({
    run,
    waiting: ACTIVITY_WAITING,
    ending: {
      one: 'executa uma atividade automática.',
      many: 'executam atividades automáticas.',
    },
  });
}

/** Os nomes numa frase: `"A"`, `"A" e "B"` ou `"A", "B" e "C"`. */
function namesPhrase(names: readonly string[]): string {
  const quoted = names.map((name) => `"${name}"`);
  const last = quoted.at(-1);
  if (quoted.length === 1) {
    return `${last}`;
  }
  return `${quoted.slice(0, -1).join(', ')} e ${last}`;
}

/**
 * A causa do processo cancelado que ainda desfaz etapas: o que o cancelamento faz e as compensações em aberto, com a
 * quantidade e o nome de cada uma.
 */
export function compensationCause(run: RunData): string {
  const names = compensationActivations(run).map(compensationName);
  const count = names.length;
  const open =
    count === 1
      ? `A desfazer agora: 1 etapa (${namesPhrase(names)}).`
      : `A desfazer agora: ${count} etapas (${namesPhrase(names)}).`;
  return `O processo foi cancelado e desfaz as etapas já concluídas, da última para a primeira. ${open}`;
}

/** A causa do processo em andamento: o marco pedido ao quadro ou o avanço normal. */
export function runningCause(run: RunData): string {
  const milestone = run.activations.find(
    (item) => item.waiting === 'milestone',
  );
  if (milestone?.milestone) {
    return `O processo pediu ao quadro para levar o cartão ao marco "${milestone.milestone}".`;
  }
  return 'O processo está seguindo para a próxima etapa.';
}
