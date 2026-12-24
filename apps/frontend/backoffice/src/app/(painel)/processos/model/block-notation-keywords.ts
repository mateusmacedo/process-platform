import type { BlockKind } from './blocks';

// NOTE: os termos incluem as variações que só a configuração do bloco revela, como o início por mensagem e a atividade
// de chamada, para quem as procura achar o tipo que as configura.
export const NOTATION_KEYWORDS: Readonly<Record<BlockKind, readonly string[]>> =
  {
    start: [
      'start event',
      'message start event',
      'timer start event',
      'evento de início por mensagem',
      'evento de início por timer',
      'começo',
      'gatilho',
      'agendamento',
    ],
    'wait-event': [
      'intermediate catch event',
      'message event',
      'receive',
      'mensagem',
    ],
    timer: ['timer', 'espera', 'prazo', 'intermediate timer event'],
    exception: [
      'boundary event',
      'error boundary event',
      'timer boundary event',
      'evento de borda de timer',
      'erro',
      'timeout',
    ],
    end: ['end event', 'término', 'encerramento', 'desfecho'],
    task: ['task', 'activity', 'atividade'],
    'human-task': ['user task', 'tarefa de usuário', 'pessoa'],
    approval: ['user task', 'approval', 'aprovar', 'revisão'],
    'automated-task': ['service task', 'sistema', 'integração', 'automação'],
    'send-message': ['send task', 'message', 'notificação', 'e-mail'],
    'for-each': ['multi-instance', 'for each', 'lista', 'repetição'],
    subprocess: [
      'subprocess',
      'sub-process',
      'call activity',
      'atividade de chamada',
    ],
    decision: ['gateway', 'xor', 'exclusive gateway', 'desvio', 'condição'],
    merge: ['xor', 'exclusive gateway', 'merge', 'join', 'convergência'],
    'inclusive-split': [
      'or gateway',
      'inclusive gateway',
      'desvio',
      'condição',
    ],
    'inclusive-join': ['or gateway', 'inclusive gateway', 'join', 'junção'],
    'parallel-split': [
      'and gateway',
      'parallel gateway',
      'fork',
      'paralelismo',
    ],
    'parallel-join': [
      'and gateway',
      'parallel gateway',
      'join',
      'sincronização',
    ],
    loop: ['loop', 'loop activity', 'repetição', 'iteração'],
    annotation: ['text annotation', 'comentário', 'nota'],
  };
