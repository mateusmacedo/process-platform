import type { GraphEdge, GraphNode } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import {
  block,
  drawingOf,
  type ExceptionParams,
  link,
  type NoteParams,
} from './drawing-kit';

export const COMPLAINT_NAME = 'Reclamação de cliente';
export const COMPLAINT_DESCRIPTION =
  'Da reclamação ao reembolso: espera o cliente com prazo e segue mesmo quando o estorno automático falha.';

const LANES = [
  { id: 'support', name: 'Atendimento' },
  { id: 'supervision', name: 'Supervisão' },
  { id: 'finance', name: 'Financeiro' },
];

const intakeBlocks: readonly GraphNode[] = [
  block({
    id: 'start',
    type: 'start',
    lane: 'support',
    data: { label: 'Início', trigger: 'manual' },
  }),
  block({
    id: 'register',
    type: 'human-task',
    lane: 'support',
    data: {
      label: 'Registrar a reclamação',
      key: 'reclamacao',
      instructions: 'Anote o que o cliente contou, sem interpretar.',
      dueIn: { amount: 4, unit: 'hours' },
      fields: [
        {
          id: 'pedido',
          label: 'Número do pedido',
          type: 'text',
          required: true,
        },
        {
          id: 'motivo',
          label: 'Motivo',
          type: 'choice',
          required: true,
          options: [
            'Produto com defeito',
            'Entrega atrasada',
            'Cobrança indevida',
          ],
        },
        {
          id: 'valor',
          label: 'Valor do pedido',
          type: 'number',
          required: true,
        },
        { id: 'relato', label: 'Relato', type: 'long-text', required: true },
      ],
    },
  }),
  block({
    id: 'ask',
    type: 'send-message',
    lane: 'support',
    data: {
      label: 'Pedir fotos e nota fiscal',
      key: 'pedido_de_provas',
      recipient: 'Cliente',
      channel: 'email',
      content:
        'Para analisar a sua reclamação, envie fotos do produto e a nota fiscal.',
    },
  }),
  block({
    id: 'answer',
    type: 'wait-event',
    lane: 'support',
    data: {
      label: 'Aguardar a resposta do cliente',
      key: 'resposta',
      eventName: 'Resposta do cliente',
      deadline: { amount: 5, unit: 'days' },
    },
  }),
  block({
    id: 'no-answer',
    type: 'end',
    lane: 'support',
    data: { label: 'Encerrada sem resposta', outcome: 'expired' },
  }),
  block({
    id: 'valid',
    type: 'decision',
    lane: 'support',
    data: {
      label: 'A reclamação procede?',
      key: 'analise',
      branches: [
        { id: 'yes', label: 'Procede' },
        { id: 'no', label: 'Não procede' },
      ],
    },
  }),
];

const refusalBlocks: readonly GraphNode[] = [
  block({
    id: 'no-refund',
    type: 'merge',
    lane: 'support',
    data: { label: 'Sem reembolso' },
  }),
  block({
    id: 'explain',
    type: 'send-message',
    lane: 'support',
    data: {
      label: 'Explicar a decisão ao cliente',
      key: 'explicacao',
      recipient: 'Cliente',
      channel: 'email',
      content:
        'Analisamos a sua reclamação e explicamos por que não cabe reembolso.',
    },
  }),
  block({
    id: 'unfounded',
    type: 'end',
    lane: 'support',
    data: { label: 'Encerrada sem reembolso', outcome: 'rejected' },
  }),
];

const refundBlocks: readonly GraphNode[] = [
  block({
    id: 'approve',
    type: 'approval',
    lane: 'supervision',
    data: {
      label: 'Aprovar o reembolso',
      key: 'reembolso',
      instructions: 'Confira as fotos e a nota fiscal antes de aprovar.',
      dueIn: { amount: 1, unit: 'days' },
      fields: [
        {
          id: 'valor',
          label: 'Valor do reembolso',
          type: 'number',
          required: true,
          initial: 'etapas.reclamacao.valor',
        },
      ],
    },
  }),
  block({
    id: 'refund',
    type: 'automated-task',
    lane: 'finance',
    data: {
      label: 'Estornar o pagamento',
      key: 'estorno',
      system: 'Gateway de pagamento',
      operation: 'Estornar a cobrança do pedido',
      inputs: 'Número do pedido e valor do reembolso',
      outputs: 'Comprovante do estorno',
      fields: [
        {
          id: 'comprovante',
          label: 'Comprovante do estorno',
          type: 'text',
          required: true,
        },
      ],
    },
  }),
  block({
    id: 'refund-by-hand',
    type: 'task',
    lane: 'finance',
    data: {
      label: 'Fazer o estorno manualmente',
      key: 'estorno_manual',
      description: 'Devolve o valor por transferência quando o gateway recusa.',
      fields: [
        {
          id: 'comprovante',
          label: 'Comprovante da transferência',
          type: 'text',
          required: true,
        },
      ],
    },
  }),
  block({
    id: 'refunded',
    type: 'merge',
    lane: 'finance',
    data: { label: 'Valor devolvido' },
  }),
  block({
    id: 'notify',
    type: 'send-message',
    lane: 'support',
    data: {
      label: 'Avisar o cliente do reembolso',
      key: 'aviso',
      recipient: 'Cliente',
      channel: 'messaging-app',
      content:
        'O valor do seu pedido foi devolvido. O comprovante segue anexo.',
    },
  }),
  block({
    id: 'solved',
    type: 'end',
    lane: 'support',
    data: { label: 'Resolvida com reembolso', outcome: 'completed' },
  }),
];

const links: readonly GraphEdge[] = [
  link({ source: 'start', target: 'register' }),
  link({ source: 'register', target: 'ask' }),
  link({ source: 'ask', target: 'answer' }),
  link({ source: 'answer', target: 'valid', handle: 'received' }),
  link({ source: 'answer', target: 'no-answer', handle: 'expired' }),
  link({ source: 'valid', target: 'approve', handle: 'yes' }),
  link({ source: 'valid', target: 'no-refund', handle: 'no' }),
  link({ source: 'approve', target: 'refund', handle: 'approved' }),
  link({ source: 'approve', target: 'no-refund', handle: 'rejected' }),
  link({ source: 'no-refund', target: 'explain' }),
  link({ source: 'explain', target: 'unfounded' }),
  link({ source: 'refund', target: 'refunded' }),
  link({ source: 'refund-failed', target: 'refund-by-hand' }),
  link({ source: 'refund-by-hand', target: 'refunded' }),
  link({ source: 'refunded', target: 'notify' }),
  link({ source: 'notify', target: 'solved' }),
];

const refundFailed: ExceptionParams = {
  taskId: 'refund',
  id: 'refund-failed',
  data: {
    label: 'Estorno recusado',
    exceptionTrigger: 'error',
    interrupting: true,
  },
};

const deadlineNote: NoteParams = {
  id: 'deadline-note',
  text: 'Sem resposta em cinco dias, a reclamação é encerrada. O cliente pode abrir outra.',
  beside: 'answer',
};

/** Desenho da reclamação: espera por evento com prazo, decisão de uma pessoa e exceção por erro no estorno. */
export function complaintDrawing(): ProcessDocument {
  return drawingOf({
    lanes: LANES,
    blocks: [...intakeBlocks, ...refusalBlocks, ...refundBlocks],
    links,
    exceptions: [refundFailed],
    notes: [deadlineNote],
  });
}
