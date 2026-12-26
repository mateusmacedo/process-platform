const KIND_TEXT: Readonly<Record<string, string>> = {
  task: 'Etapa',
  'human-task': 'Tarefa humana',
  approval: 'Aprovação',
  decision: 'Decisão exclusiva',
  'inclusive-split': 'Decisão inclusiva',
  subprocess: 'Subprocesso',
  'automated-task': 'Tarefa automatizada',
  'script-task': 'Script',
  'for-each': 'Para cada',
  'send-message': 'Enviar mensagem',
  'receive-task': 'Receber mensagem',
  timer: 'Temporizador',
  'wait-event': 'Aguardar evento',
  'throw-event': 'Lançar evento',
  compensation: 'Compensação',
  'ad-hoc': 'Avulsa',
};

const UNKNOWN_KIND = 'Etapa';

/**
 * Nome do tipo do bloco da tarefa na tela, igual ao do bloco no editor de processos.
 *
 * NOTE: a automatizada, o item do "para cada" e a mensagem são resolvidos por uma pessoa até existir a execução real
 * deles; o temporizador e a espera por evento só viram tarefa nas versões publicadas antes da semântica 2 (nas novas,
 * o motor espera sozinho) ou quando não deu para calcular o tempo da espera; a compensação é a tarefa que desfaz uma
 * etapa concluída de um processo cancelado; a avulsa é a que quem conduz a execução pediu, fora do desenho; o tipo que a
 * tela não conhece aparece como "Etapa".
 */
export function taskKindText(nodeKind: string): string {
  return Object.hasOwn(KIND_TEXT, nodeKind)
    ? KIND_TEXT[nodeKind]
    : UNKNOWN_KIND;
}
