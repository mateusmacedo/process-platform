import type {
  IncidentCause,
  IncidentData,
  IncidentDetail,
  IncidentResolutionKind,
} from '@/shared/api/run-incident-contract';

import {
  clockResolutionText,
  isBoundaryClockCause,
} from './boundary-incident-text';

const INCIDENT_CAUSE_TEXT: Readonly<Record<IncidentCause, string>> = {
  'task-expired': 'O prazo da tarefa venceu sem decisão.',
  'capacity-expired':
    'O prazo da espera por vaga venceu e a coluna do marco continuou cheia.',
  'child-failed': 'A execução filha falhou ou foi cancelada.',
  'activity-failed':
    'A atividade automática falhou e não será repetida sozinha.',
  'uncertain-effect':
    'Não se sabe se o efeito aconteceu: confira no destino antes de repetir.',
  'unhandled-error': 'Um erro foi lançado e nenhuma borda o capturou.',
  'cycle-limit': 'O ciclo passou do máximo de voltas sem seguir adiante.',
  'timer-not-evaluated':
    'A repetição de um evento de borda não pôde ser calculada, e ele não vai disparar. A atividade continua.',
  'history-limit':
    'Um evento de borda parou de se repetir: o histórico desta execução está perto do limite. A atividade continua.',
  'repetition-input':
    'O processo não conseguiu calcular quantas instâncias a etapa abre.',
};

/** O motivo que o painel escreve para cada código de falha do worker que ele conhece. */
const ACTIVITY_FAILURE_TEXT: Readonly<Record<string, string>> = {
  secret_missing: 'A conexão não tem o segredo configurado.',
  invalid_destination: 'O destino da conexão foi recusado.',
  http_client_error: 'O destino da conexão recusou a chamada (resposta 4xx).',
};

/**
 * O motivo da falha da atividade: o texto do painel para o código que ele conhece e, para um código novo, a mensagem
 * que o worker escreve para a tela; sem nenhum dos dois, vazio.
 */
function activityFailureReason(detail: IncidentDetail | undefined): string {
  if (detail === undefined) {
    return '';
  }
  const known =
    detail.code === undefined ? undefined : ACTIVITY_FAILURE_TEXT[detail.code];
  return known ?? detail.message ?? '';
}

/** A mensagem do serviço sobre o erro sem captura, com o código dele quando o erro tem um. */
function unhandledErrorText(detail: IncidentDetail | undefined): string {
  const message = detail?.message ?? INCIDENT_CAUSE_TEXT['unhandled-error'];
  return detail?.code === undefined
    ? message
    : `${message} Código: ${detail.code}.`;
}

/** O código com que o worker para a etapa cujo script falhou. */
const SCRIPT_ERROR = 'script_error';

const SCRIPT_FAILED_TEXT = 'O script da etapa falhou.';

/** A causa da etapa automática parada: a atividade que falhou ou o script, que não chama nenhuma. */
function failedStepText(detail: IncidentDetail | undefined): string {
  if (detail?.code === SCRIPT_ERROR) {
    return SCRIPT_FAILED_TEXT;
  }
  return INCIDENT_CAUSE_TEXT['activity-failed'];
}

/** A origem que não se calculou, com o que o serviço diz que a expressão precisava dar. */
function repetitionInputText(detail: IncidentDetail | undefined): string {
  const text = INCIDENT_CAUSE_TEXT['repetition-input'];
  return detail?.message === undefined ? text : `${text} ${detail.message}`;
}

/**
 * A causa do incidente em uma frase, para a coluna da lista, a janela de resolver e a situação do cartão; na falha da
 * atividade, no erro sem captura, no ciclo parado e na origem da repetição, com o motivo quando o serviço o informa. Na
 * repetição do evento de borda, a mensagem do serviço já diz a causa, o nome do evento e o que segue valendo, e toma o
 * lugar da frase do painel.
 */
export function incidentCauseText({
  cause,
  detail,
}: Pick<IncidentData, 'cause' | 'detail'>): string {
  if (cause === 'unhandled-error') {
    return unhandledErrorText(detail);
  }
  if (cause === 'cycle-limit' || isBoundaryClockCause(cause)) {
    return detail?.message ?? INCIDENT_CAUSE_TEXT[cause];
  }
  if (cause === 'repetition-input') {
    return repetitionInputText(detail);
  }
  if (cause !== 'activity-failed') {
    return INCIDENT_CAUSE_TEXT[cause];
  }
  const text = failedStepText(detail);
  const reason = activityFailureReason(detail);
  return reason === '' ? text : `${text} ${reason}`;
}

/** A causa do incidente em poucas palavras, para a linha do tempo. */
export const INCIDENT_CAUSE_SHORT: Readonly<Record<IncidentCause, string>> = {
  'task-expired': 'prazo da tarefa vencido',
  'capacity-expired': 'espera por vaga vencida',
  'child-failed': 'execução filha com falha',
  'activity-failed': 'atividade automática com falha',
  'uncertain-effect': 'efeito da atividade incerto',
  'unhandled-error': 'erro sem captura',
  'cycle-limit': 'ciclo com voltas demais',
  'timer-not-evaluated': 'repetição do evento de borda não calculada',
  'history-limit':
    'repetição do evento de borda parada, com o histórico da execução perto do limite',
  'repetition-input': 'origem da repetição não calculada',
};

/** O que cada resolução fez com a etapa, para a linha do tempo. */
export const RESOLUTION_DONE_TEXT: Readonly<
  Record<IncidentResolutionKind, string>
> = {
  retry: 'etapa repetida',
  skip: 'etapa pulada',
  confirm: 'resultado confirmado',
  reassign: 'tarefa reatribuída',
  fail: 'efeito registrado como falha',
};

/** O que se pediu para a etapa, para a linha do tempo. */
export const RESOLUTION_ASKED_TEXT: Readonly<
  Record<IncidentResolutionKind, string>
> = {
  retry: 'repetir a etapa',
  skip: 'pular a etapa',
  confirm: 'confirmar o resultado',
  reassign: 'reatribuir a tarefa',
  fail: 'registrar o efeito como falha',
};

/** O nome de cada resolução na lista de escolhas e no botão de confirmar. */
export const RESOLUTION_LABEL: Readonly<
  Record<IncidentResolutionKind, string>
> = {
  retry: 'Repetir a etapa',
  skip: 'Pular a etapa',
  confirm: 'Confirmar o resultado',
  reassign: 'Reatribuir a tarefa',
  fail: 'Registrar como falha',
};

const RETRY_HELP: Readonly<Partial<Record<IncidentCause, string>>> = {
  'task-expired':
    'A tarefa vencida sai como vencida e a etapa abre de novo, com tarefa nova e o mesmo prazo.',
  'capacity-expired':
    'O processo pede o marco ao quadro de novo, e a espera volta ao fim da fila, com prazo novo.',
  'child-failed':
    'Começa outra execução filha, a partir do começo do processo chamado.',
  'activity-failed':
    'A atividade é chamada de novo, como uma nova tentativa do efeito.',
  'uncertain-effect':
    'A atividade é chamada de novo e pode repetir o efeito, como enviar a mesma mensagem duas vezes. Confira no destino antes.',
  'cycle-limit':
    'A contagem de voltas recomeça e o processo segue deste ponto. Para sair do ciclo, cancele a execução ou corrija o que o faz voltar.',
  'repetition-input':
    'O processo calcula de novo quantas instâncias abrir, com os dados que a execução tem agora. Se o erro está na expressão do desenho, o cálculo falha outra vez.',
};

const RETRY_SCRIPT_HELP =
  'O script roda de novo com os mesmos dados. Se o problema está no script, informe o resultado ou pule a etapa.';

const CONFIRM_SCRIPT_HELP =
  'A etapa conclui com o resultado que você informar, no lugar do que o script devolveria.';

const CONFIRM_HELP: Readonly<Partial<Record<IncidentCause, string>>> = {
  'activity-failed':
    'A etapa conclui com o resultado que você informar, como se a atividade tivesse dado certo.',
  'uncertain-effect':
    'A etapa conclui com o resultado que o destino registrou, que você informa aqui.',
  'unhandled-error':
    'O caminho em que o erro saiu termina aqui, sem dados. Para parar o processo inteiro, cancele a execução.',
};

export interface ResolutionHelpParams {
  readonly kind: IncidentResolutionKind;
  readonly cause: IncidentCause;
  /** O código da falha, que separa o script da atividade. */
  readonly code?: string;
}

/** O que cada resolução faz com a etapa parada; o `retry` depende da causa e, no script, do código da falha. */
function stepResolutionHelp({
  kind,
  cause,
  code,
}: ResolutionHelpParams): string {
  const isScript = code === SCRIPT_ERROR;
  if (kind === 'retry') {
    return isScript
      ? RETRY_SCRIPT_HELP
      : (RETRY_HELP[cause] ?? 'A etapa abre de novo.');
  }
  if (kind === 'skip') {
    return 'A etapa segue sem os valores dela, pelo caminho que você escolher quando ela tem escolhas.';
  }
  if (kind === 'confirm' && isScript) {
    return CONFIRM_SCRIPT_HELP;
  }
  if (kind === 'confirm') {
    return (
      CONFIRM_HELP[cause] ?? 'A etapa conclui com os valores que você informar.'
    );
  }
  if (kind === 'fail') {
    return 'A etapa falha com o código effect_uncertain, e segue pela borda que captura esse erro. Confira no destino antes.';
  }
  return 'A tarefa reabre com o responsável que você escolher.';
}

/** O que cada resolução faz com a etapa ou, na repetição do evento de borda, com o evento. */
export function resolutionHelp(params: ResolutionHelpParams): string {
  return clockResolutionText(params)?.help ?? stepResolutionHelp(params);
}

/**
 * O nome da resolução para a causa: no erro sem captura, confirmar encerra o caminho; no ciclo parado, repetir o deixa
 * seguir.
 */
export function resolutionLabel(params: ResolutionHelpParams): string {
  const { kind, cause } = params;
  if (kind === 'confirm' && cause === 'unhandled-error') {
    return 'Encerrar o caminho';
  }
  if (kind === 'retry' && cause === 'cycle-limit') {
    return 'Continuar o ciclo';
  }
  return clockResolutionText(params)?.label ?? RESOLUTION_LABEL[kind];
}
