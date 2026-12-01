import type { GraphEdge, GraphNode } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import { block, drawingOf, link } from './drawing-kit';

export const ONBOARDING_NAME = 'Admissão de colaborador';
export const ONBOARDING_DESCRIPTION =
  'Da proposta aceita à primeira semana: o regime e o local de trabalho definem o que preparar.';

const LANES = [
  { id: 'people', name: 'Pessoas' },
  { id: 'it', name: 'TI' },
  { id: 'manager', name: 'Gestor' },
];

const registerBlocks: readonly GraphNode[] = [
  block({
    id: 'start',
    type: 'start',
    lane: 'people',
    data: {
      label: 'Proposta aceita',
      trigger: 'message',
      triggerMessage: 'Proposta aceita pelo candidato',
    },
  }),
  block({
    id: 'register',
    type: 'human-task',
    lane: 'people',
    data: {
      label: 'Registrar a admissão',
      key: 'admissao',
      instructions: 'Use os dados da proposta que o candidato aceitou.',
      dueIn: { amount: 1, unit: 'days' },
      fields: [
        { id: 'nome', label: 'Nome', type: 'text', required: true },
        { id: 'cargo', label: 'Cargo', type: 'text', required: true },
        {
          id: 'primeiro_dia',
          label: 'Primeiro dia',
          type: 'date',
          required: true,
        },
        {
          id: 'regime',
          label: 'Regime',
          type: 'choice',
          required: true,
          options: ['CLT', 'PJ'],
        },
        {
          id: 'local',
          label: 'Local de trabalho',
          type: 'choice',
          required: true,
          options: ['Loja', 'Depósito', 'Escritório', 'Remoto'],
        },
      ],
    },
  }),
  block({
    id: 'accounts',
    type: 'automated-task',
    lane: 'it',
    data: {
      label: 'Criar contas e acessos',
      key: 'contas',
      system: 'Diretório de usuários',
      operation: 'Criar o usuário e liberar os sistemas do cargo',
      inputs: 'Nome e cargo',
      outputs: 'E-mail criado',
      fields: [
        { id: 'email', label: 'E-mail criado', type: 'text', required: true },
      ],
    },
  }),
  block({
    id: 'prepare',
    type: 'inclusive-split',
    lane: 'people',
    data: {
      label: 'O que mais preparar?',
      key: 'preparo',
      automatic: true,
      branches: [
        {
          id: 'ship',
          label: 'Enviar o notebook',
          condition: 'etapas.admissao.local == "Remoto"',
        },
        {
          id: 'uniform',
          label: 'Separar o uniforme',
          condition:
            'etapas.admissao.local == "Loja" || etapas.admissao.local == "Depósito"',
        },
        {
          id: 'exam',
          label: 'Exame admissional',
          condition: 'etapas.admissao.regime == "CLT"',
        },
        {
          id: 'nothing',
          label: 'Nada além do básico',
          description: 'PJ no escritório só precisa das contas.',
        },
      ],
      defaultBranchId: 'nothing',
    },
  }),
];

const preparationBlocks: readonly GraphNode[] = [
  block({
    id: 'ship',
    type: 'task',
    lane: 'it',
    data: {
      label: 'Despachar o notebook',
      key: 'envio',
      description:
        'O número de patrimônio vem do registro feito no pedido de compra do equipamento.',
      fields: [
        {
          id: 'patrimonio',
          label: 'Número de patrimônio',
          type: 'text',
          required: true,
        },
        {
          id: 'rastreio',
          label: 'Código de rastreio',
          type: 'text',
          required: true,
        },
      ],
    },
  }),
  block({
    id: 'uniform',
    type: 'task',
    lane: 'people',
    data: {
      label: 'Separar o uniforme',
      key: 'uniforme',
      description:
        'Camisa e crachá da loja ou do depósito, no tamanho informado na proposta.',
    },
  }),
  block({
    id: 'exam',
    type: 'human-task',
    lane: 'people',
    data: {
      label: 'Agendar o exame admissional',
      key: 'exame',
      dueIn: { amount: 2, unit: 'days' },
      fields: [
        {
          id: 'data_do_exame',
          label: 'Data do exame',
          type: 'date',
          required: true,
        },
      ],
    },
  }),
  block({
    id: 'ready',
    type: 'inclusive-join',
    lane: 'people',
    data: { label: 'Tudo preparado', pairId: 'prepare' },
  }),
];

const firstWeekBlocks: readonly GraphNode[] = [
  block({
    id: 'welcome',
    type: 'send-message',
    lane: 'people',
    data: {
      label: 'Enviar as boas-vindas',
      key: 'boas_vindas',
      recipient: 'Novo colaborador',
      channel: 'email',
      content:
        'Boas-vindas! Segue o horário do primeiro dia e quem vai receber você.',
    },
  }),
  block({
    id: 'first-day',
    type: 'human-task',
    lane: 'manager',
    data: {
      label: 'Receber no primeiro dia',
      key: 'primeiro_dia',
      instructions:
        'Apresente a equipe e a rotina da área e entregue o equipamento com o termo de recebimento.',
      fields: [
        {
          id: 'patrimonio_entregue',
          label: 'Patrimônio do equipamento entregue',
          type: 'text',
          required: false,
        },
        {
          id: 'termo_assinado',
          label: 'Termo de recebimento do equipamento assinado',
          type: 'checkbox',
          required: true,
        },
      ],
    },
  }),
  block({
    id: 'first-week',
    type: 'timer',
    lane: 'manager',
    data: {
      label: 'Aguardar a primeira semana',
      timerMode: 'duration',
      duration: { amount: 1, unit: 'weeks' },
    },
  }),
  block({
    id: 'check-in',
    type: 'human-task',
    lane: 'manager',
    data: {
      label: 'Conversar sobre a primeira semana',
      key: 'conversa',
      fields: [
        {
          id: 'como_foi',
          label: 'Como foi a semana',
          type: 'long-text',
          required: true,
        },
        {
          id: 'precisa_de_apoio',
          label: 'Precisa de apoio',
          type: 'checkbox',
          required: false,
        },
      ],
    },
  }),
  block({
    id: 'end',
    type: 'end',
    lane: 'people',
    data: { label: 'Admissão concluída', outcome: 'completed' },
  }),
];

const links: readonly GraphEdge[] = [
  link({ source: 'start', target: 'register' }),
  link({ source: 'register', target: 'accounts' }),
  link({ source: 'accounts', target: 'prepare' }),
  link({ source: 'prepare', target: 'ship', handle: 'ship' }),
  link({ source: 'prepare', target: 'uniform', handle: 'uniform' }),
  link({ source: 'prepare', target: 'exam', handle: 'exam' }),
  link({ source: 'prepare', target: 'ready', handle: 'nothing' }),
  link({ source: 'ship', target: 'ready' }),
  link({ source: 'uniform', target: 'ready' }),
  link({ source: 'exam', target: 'ready' }),
  link({ source: 'ready', target: 'welcome' }),
  link({ source: 'welcome', target: 'first-day' }),
  link({ source: 'first-day', target: 'first-week' }),
  link({ source: 'first-week', target: 'check-in' }),
  link({ source: 'check-in', target: 'end' }),
];

/**
 * Desenho da admissão: a decisão inclusiva abre só os preparos que o regime e o local de trabalho pedem e, quando
 * nenhum se aplica, segue pelo caminho padrão.
 */
export function onboardingDrawing(): ProcessDocument {
  return drawingOf({
    lanes: LANES,
    blocks: [...registerBlocks, ...preparationBlocks, ...firstWeekBlocks],
    links,
  });
}
