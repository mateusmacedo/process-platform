const KIND_TEXT: Readonly<Record<string, string>> = {
  task: 'Etapa',
  'human-task': 'Tarefa humana',
  approval: 'Aprovação',
  decision: 'Decisão exclusiva',
  'inclusive-split': 'Decisão inclusiva',
  subprocess: 'Subprocesso',
  'automated-task': 'Tarefa automatizada',
  'for-each': 'Para cada',
  'send-message': 'Enviar mensagem',
  timer: 'Temporizador',
  'wait-event': 'Aguardar evento',
};

const UNKNOWN_KIND = 'Etapa';

/**
 * Nome do tipo do bloco da tarefa na tela, igual ao do bloco no editor de processos.
 *
 * NOTE: a automatizada, o item do "para cada", a mensagem, o temporizador e a espera por evento são resolvidos por uma
 * pessoa até existir a execução real deles; o tipo que a tela não conhece aparece como "Etapa".
 */
export function taskKindText(nodeKind: string): string {
  return Object.hasOwn(KIND_TEXT, nodeKind)
    ? KIND_TEXT[nodeKind]
    : UNKNOWN_KIND;
}
