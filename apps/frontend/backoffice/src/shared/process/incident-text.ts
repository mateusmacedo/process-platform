import type {
  IncidentCause,
  IncidentResolutionKind,
} from '@/shared/api/run-incident-contract';

/** A causa do incidente em uma frase, para a coluna da lista e para a situação do cartão. */
export const INCIDENT_CAUSE_TEXT: Readonly<Record<IncidentCause, string>> = {
  'task-expired': 'O prazo da tarefa venceu sem decisão.',
  'capacity-expired':
    'O prazo da espera por vaga venceu e a coluna do marco continuou cheia.',
  'child-failed': 'A execução filha falhou ou foi cancelada.',
};

/** A causa do incidente em poucas palavras, para a linha do tempo. */
export const INCIDENT_CAUSE_SHORT: Readonly<Record<IncidentCause, string>> = {
  'task-expired': 'prazo da tarefa vencido',
  'capacity-expired': 'espera por vaga vencida',
  'child-failed': 'execução filha com falha',
};

/** O que cada resolução fez com a etapa, para a linha do tempo. */
export const RESOLUTION_DONE_TEXT: Readonly<
  Record<IncidentResolutionKind, string>
> = {
  retry: 'etapa repetida',
  skip: 'etapa pulada',
  confirm: 'resultado confirmado',
  reassign: 'tarefa reatribuída',
};

/** O que se pediu para a etapa, para a linha do tempo. */
export const RESOLUTION_ASKED_TEXT: Readonly<
  Record<IncidentResolutionKind, string>
> = {
  retry: 'repetir a etapa',
  skip: 'pular a etapa',
  confirm: 'confirmar o resultado',
  reassign: 'reatribuir a tarefa',
};

/** O nome de cada resolução na lista de escolhas e no botão de confirmar. */
export const RESOLUTION_LABEL: Readonly<
  Record<IncidentResolutionKind, string>
> = {
  retry: 'Repetir a etapa',
  skip: 'Pular a etapa',
  confirm: 'Confirmar o resultado',
  reassign: 'Reatribuir a tarefa',
};

const RETRY_HELP: Readonly<Record<IncidentCause, string>> = {
  'task-expired':
    'A tarefa vencida sai como vencida e a etapa abre de novo, com tarefa nova e o mesmo prazo.',
  'capacity-expired':
    'O processo pede o marco ao quadro de novo, e a espera volta ao fim da fila, com prazo novo.',
  'child-failed':
    'Começa outra execução filha, a partir do começo do processo chamado.',
};

export interface ResolutionHelpParams {
  readonly kind: IncidentResolutionKind;
  readonly cause: IncidentCause;
}

/** O que cada resolução faz com a etapa; o `retry` depende da causa. */
export function resolutionHelp(params: ResolutionHelpParams): string {
  const { kind, cause } = params;
  if (kind === 'retry') {
    return RETRY_HELP[cause];
  }
  if (kind === 'skip') {
    return 'A etapa segue sem os valores dela, pelo caminho que você escolher quando ela tem escolhas.';
  }
  if (kind === 'confirm') {
    return 'A etapa conclui com os valores que você informar.';
  }
  return 'A tarefa reabre com o responsável que você escolher.';
}
