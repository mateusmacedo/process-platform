import type { BlockCategory, BlockKind, BlockSpec, GraphNode } from './blocks';

const SPEC_BY_KIND: Readonly<Record<BlockKind, BlockSpec>> = {
  start: {
    kind: 'start',
    label: 'Início',
    hint: 'Ponto de partida do processo.',
    category: 'events',
    input: 'none',
    output: 'single',
    outputLimit: 'many',
  },
  task: {
    kind: 'task',
    label: 'Etapa',
    hint: 'Uma atividade do processo, ainda sem responsável definido.',
    category: 'activities',
    input: 'one',
    output: 'single',
  },
  'human-task': {
    kind: 'human-task',
    label: 'Tarefa humana',
    hint: 'Atividade feita por uma pessoa com um papel definido.',
    category: 'activities',
    input: 'one',
    output: 'single',
  },
  approval: {
    kind: 'approval',
    label: 'Aprovação',
    hint: 'Uma pessoa aprova ou rejeita antes de o fluxo seguir.',
    category: 'activities',
    input: 'one',
    output: 'verdicts',
  },
  'automated-task': {
    kind: 'automated-task',
    label: 'Tarefa automatizada',
    hint: 'Operação executada por um sistema.',
    category: 'activities',
    input: 'one',
    output: 'single',
  },
  'script-task': {
    kind: 'script-task',
    label: 'Script',
    hint: 'Calcula valores com os dados das etapas anteriores, sem chamar outro sistema.',
    category: 'activities',
    input: 'one',
    output: 'single',
  },
  'for-each': {
    kind: 'for-each',
    label: 'Para cada',
    hint: 'Abre uma atividade para cada item de uma lista, com um teto de itens ao mesmo tempo.',
    category: 'activities',
    input: 'one',
    output: 'single',
  },
  'send-message': {
    kind: 'send-message',
    label: 'Enviar mensagem',
    hint: 'Envia uma mensagem e segue o fluxo.',
    category: 'activities',
    input: 'one',
    output: 'single',
  },
  'receive-task': {
    kind: 'receive-task',
    label: 'Receber mensagem',
    hint: 'Espera uma mensagem declarada no processo e segue o fluxo.',
    category: 'activities',
    input: 'one',
    output: 'single',
  },
  'wait-event': {
    kind: 'wait-event',
    label: 'Aguardar evento',
    hint: 'Espera uma mensagem, um sinal, um tempo ou um evento registrado por uma pessoa, com prazo opcional.',
    category: 'events',
    input: 'one',
    output: 'events',
  },
  'throw-event': {
    kind: 'throw-event',
    label: 'Lançar evento',
    hint: 'Registra um marco ou lança uma escalação, um sinal ou uma mensagem, e segue o fluxo.',
    category: 'events',
    input: 'one',
    output: 'single',
  },
  timer: {
    kind: 'timer',
    label: 'Temporizador',
    hint: 'Espera uma duração, uma data e horário ou a próxima vez de uma repetição.',
    category: 'events',
    input: 'one',
    output: 'single',
  },
  decision: {
    kind: 'decision',
    label: 'Decisão exclusiva',
    hint: 'Segue por um único caminho a cada passagem.',
    category: 'gateways',
    input: 'one',
    output: 'branches',
  },
  'event-gateway': {
    kind: 'event-gateway',
    label: 'Decisão por evento',
    hint: 'Espera vários eventos e segue pelo primeiro que ocorrer: uma mensagem, um sinal ou um tempo.',
    category: 'gateways',
    input: 'many',
    output: 'single',
    outputLimit: 'many',
  },
  merge: {
    kind: 'merge',
    label: 'Convergência de alternativas',
    hint: 'Reúne caminhos alternativos; cada chegada segue sozinha.',
    category: 'gateways',
    input: 'many',
    output: 'single',
  },
  'inclusive-split': {
    kind: 'inclusive-split',
    label: 'Decisão inclusiva',
    hint: 'Segue por todos os caminhos cuja condição for atendida.',
    category: 'gateways',
    input: 'one',
    output: 'branches',
  },
  'inclusive-join': {
    kind: 'inclusive-join',
    label: 'Junção inclusiva',
    hint: 'Espera os caminhos ativados pela decisão inclusiva.',
    category: 'gateways',
    input: 'many',
    output: 'single',
  },
  'parallel-split': {
    kind: 'parallel-split',
    label: 'Abertura paralela',
    hint: 'Ativa todos os caminhos ao mesmo tempo.',
    category: 'gateways',
    input: 'one',
    output: 'branches',
  },
  'parallel-join': {
    kind: 'parallel-join',
    label: 'Sincronização paralela',
    hint: 'Espera todos os caminhos da abertura paralela.',
    category: 'gateways',
    input: 'many',
    output: 'single',
  },
  loop: {
    kind: 'loop',
    label: 'Laço',
    hint: 'Repete um trecho até um máximo de passagens; depois, segue pelo limite.',
    category: 'gateways',
    input: 'many',
    output: 'passes',
  },
  exception: {
    kind: 'exception',
    label: 'Evento de borda',
    hint: 'Preso a uma atividade: segue por outro caminho com um erro, uma escalação, um sinal, uma mensagem ou o tempo.',
    category: 'events',
    input: 'none',
    output: 'single',
  },
  subprocess: {
    kind: 'subprocess',
    label: 'Subprocesso',
    hint: 'Agrupa um trecho do processo num canvas próprio.',
    category: 'activities',
    input: 'one',
    output: 'single',
  },
  end: {
    kind: 'end',
    label: 'Fim',
    hint: 'Encerra o caminho com um desfecho e pode lançar um erro, uma escalação, um sinal ou uma mensagem, ou encerrar tudo.',
    category: 'events',
    input: 'many',
    output: 'none',
  },
  annotation: {
    kind: 'annotation',
    label: 'Anotação',
    hint: 'Nota livre, sem conexões.',
    category: 'notes',
    input: 'none',
    output: 'none',
  },
  'data-object': {
    kind: 'data-object',
    label: 'Objeto de dados',
    hint: 'Um dado que as etapas leem ou gravam. Só documenta o processo.',
    category: 'data',
    input: 'none',
    output: 'none',
  },
};

export interface CategorySpec {
  readonly category: BlockCategory;
  readonly label: string;
}

/** Grupos da biblioteca, na ordem da tela. */
export const BLOCK_CATEGORIES: readonly CategorySpec[] = [
  { category: 'events', label: 'Eventos' },
  { category: 'activities', label: 'Atividades' },
  { category: 'gateways', label: 'Desvios' },
  { category: 'data', label: 'Dados' },
  { category: 'notes', label: 'Notas' },
];

/** Os blocos na ordem da biblioteca. */
export const BLOCK_SPECS: readonly BlockSpec[] = [
  SPEC_BY_KIND.start,
  SPEC_BY_KIND['wait-event'],
  SPEC_BY_KIND['throw-event'],
  SPEC_BY_KIND.timer,
  SPEC_BY_KIND.exception,
  SPEC_BY_KIND.end,
  SPEC_BY_KIND.task,
  SPEC_BY_KIND['human-task'],
  SPEC_BY_KIND.approval,
  SPEC_BY_KIND['automated-task'],
  SPEC_BY_KIND['script-task'],
  SPEC_BY_KIND['for-each'],
  SPEC_BY_KIND['send-message'],
  SPEC_BY_KIND['receive-task'],
  SPEC_BY_KIND.subprocess,
  SPEC_BY_KIND.decision,
  SPEC_BY_KIND['event-gateway'],
  SPEC_BY_KIND.merge,
  SPEC_BY_KIND['inclusive-split'],
  SPEC_BY_KIND['inclusive-join'],
  SPEC_BY_KIND['parallel-split'],
  SPEC_BY_KIND['parallel-join'],
  SPEC_BY_KIND.loop,
  SPEC_BY_KIND['data-object'],
  SPEC_BY_KIND.annotation,
];

export function isBlockKind(value: unknown): value is BlockKind {
  return typeof value === 'string' && Object.hasOwn(SPEC_BY_KIND, value);
}

/** Tipo do bloco; um nó sem tipo conhecido conta como Etapa, o tipo padrão. */
export function kindOf(node: Pick<GraphNode, 'type'>): BlockKind {
  return isBlockKind(node.type) ? node.type : 'task';
}

export function specOf(kind: BlockKind): BlockSpec {
  return SPEC_BY_KIND[kind];
}

/** Nome do bloco na tela: o título dado pelo usuário ou, vazio, o nome do tipo. */
export function blockName(node: Pick<GraphNode, 'type' | 'data'>): string {
  return node.data.label.trim() || specOf(kindOf(node)).label;
}

/** Tipos que só aparecem no desenho: a execução não passa por eles, e eles não têm estado. */
export function isOutOfFlow(kind: BlockKind): boolean {
  return kind === 'annotation' || kind === 'data-object';
}

/** Tipos que se dividem em ramos com nome. */
export function hasBranches(kind: BlockKind): boolean {
  return specOf(kind).output === 'branches';
}

/** Tipos de atividade feitos por uma pessoa com papel definido; com raias, o papel é o da raia do bloco. */
export function hasRole(kind: BlockKind): boolean {
  return kind === 'human-task' || kind === 'approval';
}

/** Toda atividade aceita um Evento de borda, por ser uma atividade, como no catálogo do `process`. */
export function acceptsExceptions(kind: BlockKind): boolean {
  return specOf(kind).category === 'activities';
}

/**
 * Atividades sem papel que também têm campos: a Etapa e o "para cada", que registram um resultado ao concluir, e o
 * Script, que devolve os dele. A tarefa automatizada e o envio de mensagem não entram: o resultado deles é a saída da
 * atividade do catálogo.
 */
const STEP_FIELD_KINDS: ReadonlySet<BlockKind> = new Set([
  'task',
  'for-each',
  'script-task',
]);

/** Tipos de atividade em que o desenho declara campos: os que a pessoa preenche ou os que o script devolve. */
export function hasStepFields(kind: BlockKind): boolean {
  return hasRole(kind) || STEP_FIELD_KINDS.has(kind);
}

/** Tipos que executam uma atividade do catálogo, com uma conexão do espaço e as expressões da entrada. */
export function usesActivity(kind: BlockKind): boolean {
  return kind === 'automated-task' || kind === 'send-message';
}

/** Par de cada tipo que referencia uma abertura: a sincronização aponta a abertura paralela; a junção, a inclusiva. */
export const PAIRED_SPLIT: Readonly<Partial<Record<BlockKind, BlockKind>>> = {
  'parallel-join': 'parallel-split',
  'inclusive-join': 'inclusive-split',
};
