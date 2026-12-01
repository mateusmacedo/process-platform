import type { GraphEdge, GraphNode } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import {
  block,
  drawingOf,
  type ExceptionParams,
  link,
  type NoteParams,
} from './drawing-kit';
import { paymentBlockData } from './purchase-payment';

export const PURCHASE_NAME = 'Pedido de compra';
export const PURCHASE_DESCRIPTION =
  'Do pedido à compra recebida: alçada por valor, cotação e orçamento em paralelo, pagamento e registro de patrimônio.';

const LANES = [
  { id: 'requester', name: 'Solicitante' },
  { id: 'purchasing', name: 'Compras' },
  { id: 'board', name: 'Diretoria' },
  { id: 'finance', name: 'Financeiro' },
];

const requestBlocks: readonly GraphNode[] = [
  block({
    id: 'start',
    type: 'start',
    lane: 'requester',
    data: { label: 'Início', trigger: 'manual' },
  }),
  block({
    id: 'request',
    type: 'human-task',
    lane: 'requester',
    data: {
      label: 'Preencher o pedido',
      key: 'pedido',
      description: 'Reúne os dados da compra.',
      instructions: 'Informe o item, o valor estimado e para quando precisa.',
      expectedResult: 'Pedido completo, pronto para seguir.',
      dueIn: { amount: 1, unit: 'days' },
      fields: [
        { id: 'item', label: 'Item', type: 'text', required: true },
        {
          id: 'valor',
          label: 'Valor estimado',
          type: 'number',
          required: true,
        },
        {
          id: 'tipo',
          label: 'Tipo de compra',
          type: 'choice',
          required: true,
          options: ['Bem patrimonial', 'Material de consumo', 'Serviço'],
        },
        {
          id: 'centro_de_custo',
          label: 'Centro de custo',
          type: 'choice',
          required: true,
          options: ['Vendas', 'Lojas', 'Logística', 'Administrativo'],
        },
        {
          id: 'data_desejada',
          label: 'Data desejada',
          type: 'date',
          required: false,
        },
        { id: 'urgente', label: 'Urgente', type: 'checkbox', required: false },
        {
          id: 'justificativa',
          label: 'Justificativa',
          type: 'long-text',
          required: true,
        },
      ],
    },
  }),
];

const approvalBlocks: readonly GraphNode[] = [
  block({
    id: 'approve',
    type: 'approval',
    lane: 'board',
    data: {
      label: 'Aprovar a compra',
      key: 'aprovacao',
      description: 'Decide se a compra segue.',
      instructions: 'Confira a justificativa e o orçamento do centro de custo.',
      dueIn: { amount: 2, unit: 'days' },
      fields: [
        {
          id: 'teto',
          label: 'Valor máximo aprovado',
          type: 'number',
          required: false,
          initial: 'etapas.pedido.valor',
        },
      ],
    },
  }),
  block({
    id: 'refused',
    type: 'end',
    lane: 'board',
    data: { label: 'Compra recusada', outcome: 'rejected' },
  }),
];

const ruleBlocks: readonly GraphNode[] = [
  block({
    id: 'threshold',
    type: 'decision',
    lane: 'purchasing',
    data: {
      label: 'Precisa da diretoria?',
      key: 'alcada',
      automatic: true,
      branches: [
        { id: 'yes', label: 'Sim', condition: 'etapas.pedido.valor > 5000' },
        {
          id: 'no',
          label: 'Não',
          description: 'Até R$ 5.000 a compra segue sem a diretoria.',
        },
      ],
      defaultBranchId: 'no',
    },
  }),
  block({
    id: 'released',
    type: 'merge',
    lane: 'purchasing',
    data: { label: 'Compra liberada' },
  }),
  block({
    id: 'remind',
    type: 'send-message',
    lane: 'purchasing',
    data: {
      label: 'Lembrar a diretoria',
      key: 'lembrete',
      recipient: 'Diretoria',
      channel: 'in-app',
      content: 'Há um pedido de compra aguardando a sua aprovação.',
    },
  }),
  block({
    id: 'reminded',
    type: 'end',
    lane: 'purchasing',
    data: {
      label: 'Lembrete enviado',
      outcome: 'other',
      outcomeLabel: 'Lembrete enviado',
    },
  }),
  block({
    id: 'asset',
    type: 'decision',
    lane: 'finance',
    data: {
      label: 'É bem patrimonial?',
      key: 'patrimonial',
      automatic: true,
      branches: [
        {
          id: 'yes',
          label: 'Sim',
          condition: 'etapas.pedido.tipo == "Bem patrimonial"',
        },
        {
          id: 'no',
          label: 'Não',
          description: 'Material de consumo e serviço não recebem etiqueta.',
        },
      ],
      defaultBranchId: 'no',
    },
  }),
  block({
    id: 'register-asset',
    type: 'human-task',
    lane: 'finance',
    data: {
      label: 'Registrar no patrimônio',
      key: 'patrimonio',
      description:
        'Cada equipamento ou móvel recebe uma etiqueta. É este número que a admissão e o desligamento usam.',
      instructions: 'Etiquete cada item e anote os números na ordem.',
      dueIn: { amount: 2, unit: 'days' },
      fields: [
        {
          id: 'numeros',
          label: 'Números de patrimônio',
          type: 'text',
          required: true,
        },
        { id: 'local', label: 'Local de uso', type: 'text', required: false },
      ],
    },
  }),
  block({
    id: 'closed',
    type: 'merge',
    lane: 'finance',
    data: { label: 'Compra encerrada' },
  }),
];

const buyingBlocks: readonly GraphNode[] = [
  block({
    id: 'split',
    type: 'parallel-split',
    lane: 'purchasing',
    data: {
      label: 'Cotar e reservar',
      branches: [
        { id: 'quotes', label: 'Cotações' },
        { id: 'budget', label: 'Orçamento' },
      ],
    },
  }),
  block({
    id: 'quotes',
    type: 'task',
    lane: 'purchasing',
    data: {
      label: 'Pedir três cotações',
      key: 'cotacoes',
      description: 'Pede preço a três fornecedores e fecha com o melhor.',
      fields: [
        {
          id: 'fornecedor',
          label: 'Fornecedor escolhido',
          type: 'text',
          required: true,
        },
        {
          id: 'valor_fechado',
          label: 'Valor fechado',
          type: 'number',
          required: true,
          initial: 'etapas.pedido.valor',
        },
        {
          id: 'entrega',
          label: 'Entrega prevista',
          type: 'date',
          required: false,
        },
      ],
    },
  }),
  block({
    id: 'budget',
    type: 'task',
    lane: 'finance',
    data: {
      label: 'Reservar o orçamento',
      key: 'orcamento',
      description: 'Reserva o valor no centro de custo do pedido.',
      fields: [
        {
          id: 'reserva',
          label: 'Número da reserva',
          type: 'text',
          required: true,
        },
      ],
    },
  }),
  block({
    id: 'join',
    type: 'parallel-join',
    lane: 'purchasing',
    data: { label: 'Cotação e orçamento prontos', pairId: 'split' },
  }),
  block({
    id: 'payment',
    type: 'subprocess',
    lane: 'finance',
    data: paymentBlockData(),
  }),
  block({
    id: 'receive',
    type: 'human-task',
    lane: 'requester',
    data: {
      label: 'Confirmar o recebimento',
      key: 'recebimento',
      instructions: 'Confira se o que chegou é o que foi pedido.',
      dueIn: { amount: 2, unit: 'days' },
      fields: [
        {
          id: 'recebido_em',
          label: 'Recebido em',
          type: 'date',
          required: true,
        },
        {
          id: 'conforme',
          label: 'Chegou conforme o pedido',
          type: 'checkbox',
          required: false,
        },
      ],
    },
  }),
  block({
    id: 'end',
    type: 'end',
    lane: 'requester',
    data: { label: 'Compra feita', outcome: 'completed' },
  }),
];

const buyingLinks: readonly GraphEdge[] = [
  link({ source: 'start', target: 'request' }),
  link({ source: 'approve', target: 'refused', handle: 'rejected' }),
  link({ source: 'split', target: 'quotes', handle: 'quotes' }),
  link({ source: 'split', target: 'budget', handle: 'budget' }),
  link({ source: 'quotes', target: 'join' }),
  link({ source: 'budget', target: 'join' }),
  link({ source: 'join', target: 'payment' }),
  link({ source: 'payment', target: 'receive' }),
];

/** Na primeira versão, toda compra passava pela diretoria. */
const everyRequestLinks: readonly GraphEdge[] = [
  link({ source: 'request', target: 'approve' }),
  link({ source: 'approve', target: 'split', handle: 'approved' }),
  link({ source: 'receive', target: 'end' }),
];

const byAmountLinks: readonly GraphEdge[] = [
  link({ source: 'request', target: 'threshold' }),
  link({ source: 'threshold', target: 'approve', handle: 'yes' }),
  link({ source: 'threshold', target: 'released', handle: 'no' }),
  link({ source: 'approve', target: 'released', handle: 'approved' }),
  link({ source: 'released', target: 'split' }),
  link({ source: 'approve-late', target: 'remind' }),
  link({ source: 'remind', target: 'reminded' }),
  link({ source: 'receive', target: 'asset' }),
  link({ source: 'asset', target: 'register-asset', handle: 'yes' }),
  link({ source: 'asset', target: 'closed', handle: 'no' }),
  link({ source: 'register-asset', target: 'closed' }),
  link({ source: 'closed', target: 'end' }),
];

const lateApproval: ExceptionParams = {
  taskId: 'approve',
  id: 'approve-late',
  data: {
    label: 'Aprovação atrasada',
    exceptionTrigger: 'timeout',
    timeout: { amount: 3, unit: 'days' },
    interrupting: false,
  },
};

const thresholdNote: NoteParams = {
  id: 'threshold-note',
  text: 'A alçada é calculada com o valor estimado do pedido: acima de R$ 5.000, a diretoria decide.',
  beside: 'threshold',
  side: 'left',
};

export interface PurchaseDrawingParams {
  /**
   * As regras da segunda versão: só a compra acima de R$ 5.000 vai à diretoria, e o bem patrimonial recebido passa
   * pelo registro de patrimônio.
   */
  readonly byAmount: boolean;
}

/** Desenho do pedido de compra, na versão sem as regras de alçada e de patrimônio ou na versão com elas. */
export function purchaseDrawing({
  byAmount,
}: PurchaseDrawingParams): ProcessDocument {
  if (!byAmount) {
    return drawingOf({
      lanes: LANES,
      blocks: [...requestBlocks, ...approvalBlocks, ...buyingBlocks],
      links: [...buyingLinks, ...everyRequestLinks],
    });
  }
  return drawingOf({
    lanes: LANES,
    blocks: [
      ...requestBlocks,
      ...ruleBlocks,
      ...approvalBlocks,
      ...buyingBlocks,
    ],
    links: [...buyingLinks, ...byAmountLinks],
    exceptions: [lateApproval],
    notes: [thresholdNote],
  });
}
