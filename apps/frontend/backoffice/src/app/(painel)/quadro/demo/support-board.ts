import type { Board, BoardLabel, BoardPerson } from '../model/board';
import { createBoard } from '../model/board-state';
import {
  chose,
  commented,
  completed,
  raised,
  runScript,
  type ScriptStep,
  started,
} from './board-script';
import { COMPLAINT_ID, publishedProcess } from './demo-processes';
import { STATE_LANES, STATE_RULES } from './state-lanes';

const IGOR = 'Igor Santos';
const JULIA = 'Júlia Farias';
const BRUNO = 'Bruno Reis';

const people: readonly BoardPerson[] = [
  { id: 'person-1', name: IGOR },
  { id: 'person-2', name: JULIA },
  { id: 'person-3', name: BRUNO },
];

const labels: readonly BoardLabel[] = [
  { id: 'label-1', name: 'Defeito', color: 'danger' },
  { id: 'label-2', name: 'Atraso', color: 'warning' },
  { id: 'label-3', name: 'Cobrança', color: 'info' },
];

/**
 * O quadro de Atendimento antes de qualquer processo começar. As colunas dizem o estado do trabalho: a reclamação que
 * depende do cliente ou de outra área fica em Aguardando, seja qual for a etapa do processo.
 */
function supportStart(): Board {
  return createBoard({
    labels,
    config: {
      keyPrefix: 'ATD',
      people,
      doneLaneId: STATE_LANES.done.id,
      rules: STATE_RULES,
    },
    lanes: [
      {
        ...STATE_LANES.todo,
        cards: [
          {
            id: 'card-7',
            number: 7,
            title: 'Atualizar as respostas prontas sobre prazo de entrega',
            description:
              'Os prazos mudam com o contrato novo de frete; até lá, as respostas prometem o que não se cumpre.',
            assigneeId: 'person-1',
            dueDate: '2026-11-30',
          },
        ],
      },
      {
        ...STATE_LANES.doing,
        cards: [
          {
            id: 'card-4',
            number: 4,
            title: 'Guarda-roupa entregue com dez dias de atraso',
            labelIds: ['label-2'],
            assigneeId: 'person-3',
          },
          {
            id: 'card-1',
            number: 1,
            title: 'Cadeira entregue com o pé solto',
            labelIds: ['label-1'],
            assigneeId: 'person-1',
          },
          {
            id: 'card-3',
            number: 3,
            title: 'Frete cobrado em pedido com frete grátis',
            labelIds: ['label-3'],
            assigneeId: 'person-1',
          },
          {
            id: 'card-8',
            number: 8,
            title: 'Poltrona com o tecido desbotado',
            labelIds: ['label-1'],
            assigneeId: 'person-1',
          },
        ],
      },
      {
        ...STATE_LANES.waiting,
        cards: [
          {
            id: 'card-6',
            number: 6,
            title: 'Mesa de jantar entregue com o tampo riscado',
            labelIds: ['label-1'],
            assigneeId: 'person-1',
          },
          {
            id: 'card-5',
            number: 5,
            title: 'Cobrança em duplicidade no cartão',
            labelIds: ['label-3'],
            assigneeId: 'person-2',
          },
          {
            id: 'card-2',
            number: 2,
            title: 'Sofá chegou em cor diferente da pedida',
            labelIds: ['label-1'],
            assigneeId: 'person-1',
          },
        ],
      },
      { ...STATE_LANES.done, cards: [] },
    ],
  });
}

interface IntakeParams {
  readonly cardId: string;
  /** Dia em que a reclamação chegou, `AAAA-MM-DD`. */
  readonly day: string;
  readonly order: string;
  readonly reason: string;
  /** Valor do pedido, como a pessoa o digita. */
  readonly amount: string;
  readonly report: string;
}

/** A reclamação entra: o processo começa, o atendente a registra e pede as provas ao cliente. */
function intake(params: IntakeParams): readonly ScriptStep[] {
  const { cardId, day } = params;
  const process = publishedProcess({ definitionId: COMPLAINT_ID });
  return [
    started({ at: `${day}T13:00:00.000Z`, cardId, by: IGOR, process }),
    completed({
      at: `${day}T13:10:00.000Z`,
      cardId,
      by: IGOR,
      stepRef: 'register',
      values: {
        pedido: params.order,
        motivo: params.reason,
        valor: params.amount,
        relato: params.report,
      },
    }),
    completed({ at: `${day}T13:20:00.000Z`, cardId, by: IGOR, stepRef: 'ask' }),
  ];
}

/** Reclamação resolvida de ponta a ponta, com o estorno automático. */
function looseChairLeg(): readonly ScriptStep[] {
  const cardId = 'card-1';
  return [
    ...intake({
      cardId,
      day: '2026-10-28',
      order: 'PED-46102',
      reason: 'Produto com defeito',
      amount: '389',
      report: 'A cadeira chegou com um dos pés soltos e não firma no chão.',
    }),
    chose({
      at: '2026-10-29T14:00:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'answer',
      exitIds: ['received'],
      note: 'O cliente enviou três fotos e a nota fiscal.',
    }),
    chose({
      at: '2026-10-29T14:30:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'valid',
      exitIds: ['yes'],
    }),
    chose({
      at: '2026-10-30T13:00:00.000Z',
      cardId,
      by: JULIA,
      stepRef: 'approve',
      exitIds: ['approved'],
      values: { valor: '389' },
    }),
    completed({
      at: '2026-10-30T13:05:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'refund',
      values: { comprovante: 'EST-2026-00871' },
    }),
    completed({
      at: '2026-10-30T13:30:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'notify',
    }),
  ];
}

/** O cliente não respondeu em cinco dias, e a espera terminou pelo prazo. */
function wrongSofaColor(): readonly ScriptStep[] {
  const cardId = 'card-2';
  return [
    ...intake({
      cardId,
      day: '2026-11-09',
      order: 'PED-46877',
      reason: 'Produto com defeito',
      amount: '4120',
      report: 'O sofá veio cinza, e o pedido era bege.',
    }),
    chose({
      at: '2026-11-14T13:30:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'answer',
      exitIds: ['expired'],
      note: 'Cinco dias sem resposta do cliente.',
    }),
  ];
}

/** A análise concluiu que a cobrança do frete estava certa pela tabela atual, e o cliente recebeu a explicação. */
function chargedFreight(): readonly ScriptStep[] {
  const cardId = 'card-3';
  return [
    ...intake({
      cardId,
      day: '2026-11-10',
      order: 'PED-45310',
      reason: 'Cobrança indevida',
      amount: '1190',
      report: 'O cliente diz que o site prometia frete grátis e cobrou R$ 89.',
    }),
    chose({
      at: '2026-11-11T14:00:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'answer',
      exitIds: ['received'],
    }),
    chose({
      at: '2026-11-11T15:00:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'valid',
      exitIds: ['no'],
      note: 'O endereço fica fora da área de frete grátis da tabela atual.',
    }),
    completed({
      at: '2026-11-11T15:30:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'explain',
    }),
  ];
}

/** Reembolso parcial aprovado: o gateway recusou o estorno, e a exceção levou a etapa para o estorno manual. */
function lateWardrobe(): readonly ScriptStep[] {
  const cardId = 'card-4';
  return [
    ...intake({
      cardId,
      day: '2026-11-20',
      order: 'PED-47514',
      reason: 'Entrega atrasada',
      amount: '3460',
      report: 'O guarda-roupa chegou dez dias depois da data combinada.',
    }),
    chose({
      at: '2026-11-21T14:00:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'answer',
      exitIds: ['received'],
    }),
    chose({
      at: '2026-11-21T14:20:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'valid',
      exitIds: ['yes'],
      note: 'O rastreio da transportadora confirma o atraso.',
    }),
    chose({
      at: '2026-11-24T13:00:00.000Z',
      cardId,
      by: JULIA,
      stepRef: 'approve',
      exitIds: ['approved'],
      note: 'Reembolso de 10% pelo atraso, como prevê a política de entrega.',
      values: { valor: '346' },
    }),
    raised({
      at: '2026-11-24T13:05:00.000Z',
      cardId,
      by: BRUNO,
      stepRef: 'refund',
      eventId: 'refund-failed',
      note: 'O gateway não aceita estorno parcial neste pedido.',
    }),
  ];
}

/** A reclamação procede, e o reembolso espera a supervisão. */
function doubleCharge(): readonly ScriptStep[] {
  const cardId = 'card-5';
  return [
    ...intake({
      cardId,
      day: '2026-11-25',
      order: 'PED-47990',
      reason: 'Cobrança indevida',
      amount: '1249.9',
      report: 'O valor do pedido foi cobrado duas vezes na fatura do cartão.',
    }),
    chose({
      at: '2026-11-26T14:00:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'answer',
      exitIds: ['received'],
      note: 'O cliente enviou a fatura com as duas cobranças.',
    }),
    chose({
      at: '2026-11-26T14:20:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'valid',
      exitIds: ['yes'],
    }),
    commented({
      at: '2026-11-26T15:00:00.000Z',
      cardId,
      author: BRUNO,
      text: 'O Rafael, analista financeiro que entrou esta semana, vai conferir a cobrança no gateway antes do reembolso.',
    }),
  ];
}

/** O atendente achou que procedia, mas a supervisão recusou o reembolso, e o cliente recebeu a explicação. */
function fadedArmchair(): readonly ScriptStep[] {
  const cardId = 'card-8';
  return [
    ...intake({
      cardId,
      day: '2026-11-12',
      order: 'PED-46530',
      reason: 'Produto com defeito',
      amount: '1780',
      report: 'O tecido da poltrona desbotou em quatro meses.',
    }),
    chose({
      at: '2026-11-13T14:00:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'answer',
      exitIds: ['received'],
    }),
    chose({
      at: '2026-11-13T14:20:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'valid',
      exitIds: ['yes'],
      note: 'O cliente diz que a poltrona fica longe da janela.',
    }),
    chose({
      at: '2026-11-14T13:00:00.000Z',
      cardId,
      by: JULIA,
      stepRef: 'approve',
      exitIds: ['rejected'],
      note: 'As fotos mostram desbotamento por sol direto, fora da garantia.',
      // NOTE: o campo começa com o valor do pedido, e a tela o envia como está também na recusa.
      values: { valor: '1780' },
    }),
    completed({
      at: '2026-11-14T13:30:00.000Z',
      cardId,
      by: IGOR,
      stepRef: 'explain',
    }),
  ];
}

/** Reclamação de ontem, à espera das fotos do cliente. */
function scratchedTable(): readonly ScriptStep[] {
  return intake({
    cardId: 'card-6',
    day: '2026-11-27',
    order: 'PED-48213',
    reason: 'Produto com defeito',
    amount: '2890',
    report: 'A mesa chegou com um risco de uns vinte centímetros no tampo.',
  });
}

/**
 * Quadro de Atendimento: sete reclamações, uma em cada desfecho ou ponto de parada do processo, e a atualização das
 * respostas prontas, sem processo. Os roteiros rodam na ordem em que cada reclamação parou.
 */
export function supportBoard(): Board {
  return runScript({
    start: supportStart(),
    steps: [
      ...looseChairLeg(),
      ...wrongSofaColor(),
      ...chargedFreight(),
      ...fadedArmchair(),
      ...lateWardrobe(),
      ...doubleCharge(),
      ...scratchedTable(),
    ],
  });
}
