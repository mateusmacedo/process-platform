import type { ProposedPart } from '../assistance-service/suggestion-store';

/**
 * O caso D-01 (issue #278), com o texto e as respostas do roteiro determinístico do consumidor
 * (`DescribeProcessScripts.java`): duas perguntas de lacuna e, na terceira rodada, o processo inteiro.
 */
export const D01_TEXT =
  'O solicitante informa o valor do pedido. Quando houver urgência, precisa justificar. Os pedidos de valor alto passam pela Diretoria. Os demais vão para Compras.';

export const D01_THRESHOLD_QUESTION = 'Que valor exige aprovação da Diretoria?';
export const D01_REFUSAL_QUESTION =
  'O que acontece quando a Diretoria recusa o pedido?';
export const D01_THRESHOLD_ANSWER = 'acima de mil';
export const D01_REFUSAL_ANSWER = 'O pedido é encerrado como recusado';
export const D01_UNDERSTANDING =
  'Um pedido com valor, que passa pela Diretoria quando é alto e segue para Compras.';

/** Quantos blocos e ligações o processo inteiro tem. */
export const D01_BLOCKS = 8;
export const D01_CONNECTIONS = 8;

const HIGH_VALUE = 'Os pedidos de valor alto passam pela Diretoria';
const THE_OTHERS = 'Os demais vão para Compras';
const URGENCY = 'Quando houver urgência, precisa justificar';

/** Uma parte e o que o canvas mostra a mais quando ela chega. */
export interface D01Part {
  readonly part: ProposedPart;
  readonly addsBlock: boolean;
  readonly addsConnection: boolean;
}

interface Understanding {
  readonly said: string;
  readonly excerpt?: string;
}

function understanding({ said, excerpt = '' }: Understanding): D01Part {
  const part: ProposedPart = {
    kind: 'understanding',
    understanding: said,
    sourceExcerpt: excerpt,
    content: {},
  };
  return { part, addsBlock: false, addsConnection: false };
}

function question(asked: string): D01Part {
  const part: ProposedPart = {
    kind: 'question',
    understanding: '',
    sourceExcerpt: '',
    content: {
      openQuestions: [{ question: asked, options: [], nodeId: '' }],
    },
  };
  return { part, addsBlock: false, addsConnection: false };
}

interface Operation {
  readonly type: string;
  readonly [field: string]: unknown;
}

function operation(said: Operation): D01Part {
  const source = typeof said.source === 'string' ? said.source : '';
  const part: ProposedPart = {
    kind: 'operation',
    understanding: '',
    sourceExcerpt: source,
    content: { operations: [said] },
  };
  return {
    part,
    addsBlock: said.type === 'addStep',
    addsConnection: said.type === 'connect',
  };
}

interface Step {
  readonly id: string;
  readonly kind: string;
  readonly label: string;
  readonly source?: string;
}

function step(said: Step): D01Part {
  return operation({ type: 'addStep', ...said });
}

interface Link {
  readonly nodeId: string;
  readonly port: string;
  readonly targetId: string;
}

function link(said: Link): D01Part {
  return operation({ type: 'connect', ...said });
}

/** O que toda rodada repete: o entendimento e o pedido com os campos. */
const THE_REQUEST: readonly D01Part[] = [
  understanding({ said: D01_UNDERSTANDING, excerpt: D01_TEXT }),
  step({ id: 'n1', kind: 'start', label: 'Início' }),
  step({
    id: 'n2',
    kind: 'human-task',
    label: 'Informar pedido',
    source: D01_TEXT,
  }),
  link({ nodeId: 'n1', port: 'out', targetId: 'n2' }),
  operation({
    type: 'addField',
    id: 'f1',
    nodeId: 'n2',
    label: 'Valor',
    source: D01_TEXT,
    fieldType: 'number',
    key: 'valor',
    required: true,
  }),
  operation({
    type: 'addField',
    id: 'f2',
    nodeId: 'n2',
    label: 'Urgente',
    source: URGENCY,
    fieldType: 'checkbox',
    key: 'urgente',
  }),
  operation({
    type: 'addField',
    id: 'f3',
    nodeId: 'n2',
    label: 'Justificativa',
    source: URGENCY,
    fieldType: 'long-text',
    key: 'justificativa',
  }),
  operation({
    type: 'setFieldRule',
    nodeId: 'n2',
    fieldId: 'f3',
    source: URGENCY,
    required: true,
    dataKey: 'urgente',
    operator: '==',
    value: 'true',
  }),
];

const THE_STEPS: readonly D01Part[] = [
  step({
    id: 'n3',
    kind: 'decision',
    label: 'Valor alto?',
    source: HIGH_VALUE,
  }),
  operation({
    type: 'addBranch',
    id: 'b1',
    nodeId: 'n3',
    label: 'Valor alto',
    source: HIGH_VALUE,
  }),
  operation({
    type: 'addBranch',
    id: 'b2',
    nodeId: 'n3',
    label: 'Demais',
    source: THE_OTHERS,
  }),
  step({
    id: 'n4',
    kind: 'approval',
    label: 'Aprovação Diretoria',
    source: HIGH_VALUE,
  }),
  step({ id: 'n5', kind: 'merge', label: 'Convergência' }),
  step({ id: 'n6', kind: 'human-task', label: 'Compras', source: THE_OTHERS }),
  step({ id: 'n7', kind: 'end', label: 'Fim' }),
  step({ id: 'n8', kind: 'end', label: 'Fim de recusa' }),
];

const THE_LINKS: readonly D01Part[] = [
  link({ nodeId: 'n2', port: 'out', targetId: 'n3' }),
  link({ nodeId: 'n3', port: 'b1', targetId: 'n4' }),
  link({ nodeId: 'n3', port: 'b2', targetId: 'n5' }),
  link({ nodeId: 'n4', port: 'approved', targetId: 'n5' }),
  link({ nodeId: 'n4', port: 'rejected', targetId: 'n8' }),
  link({ nodeId: 'n5', port: 'out', targetId: 'n6' }),
  link({ nodeId: 'n6', port: 'out', targetId: 'n7' }),
];

const ROUTING_AND_ASSIGNEES: readonly D01Part[] = [
  operation({
    type: 'setBranchComparison',
    nodeId: 'n3',
    branchId: 'b1',
    source: HIGH_VALUE,
    dataNodeId: 'n2',
    dataKey: 'valor',
    operator: '>',
    value: '1000',
  }),
  operation({
    type: 'setDefaultBranch',
    nodeId: 'n3',
    branchId: 'b2',
    source: THE_OTHERS,
  }),
  operation({
    type: 'setAssignee',
    nodeId: 'n2',
    source: D01_TEXT,
    assignee: 'o solicitante',
  }),
  operation({
    type: 'setAssignee',
    nodeId: 'n4',
    source: HIGH_VALUE,
    assignee: 'Diretoria',
  }),
  operation({
    type: 'setAssignee',
    nodeId: 'n6',
    source: THE_OTHERS,
    assignee: 'Compras',
  }),
];

export const D01_FIRST_ROUND: readonly D01Part[] = [
  ...THE_REQUEST,
  question(D01_THRESHOLD_QUESTION),
];

export const D01_SECOND_ROUND: readonly D01Part[] = [
  ...THE_REQUEST,
  understanding({ said: 'Entendi: acima de R$ 1.000 passa pela Diretoria.' }),
  question(D01_REFUSAL_QUESTION),
];

export const D01_WHOLE_PROCESS: readonly D01Part[] = [
  ...THE_REQUEST,
  ...THE_STEPS,
  ...THE_LINKS,
  ...ROUTING_AND_ASSIGNEES,
];
