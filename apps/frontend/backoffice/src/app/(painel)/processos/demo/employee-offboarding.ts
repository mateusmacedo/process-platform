import type { ProcessDocument } from '../model/document';
import { block, drawingOf, link } from './drawing-kit';

export const OFFBOARDING_NAME = 'Desligamento de colaborador';
export const OFFBOARDING_DESCRIPTION =
  'Do aviso ao último dia: acessos, devolução do equipamento pelo patrimônio e rescisão em paralelo.';

const LANES = [
  { id: 'people', name: 'Pessoas' },
  { id: 'it', name: 'TI' },
  { id: 'finance', name: 'Financeiro' },
];

/**
 * Desenho do desligamento: as três frentes andam em paralelo, e o equipamento devolvido é conferido contra o número de
 * patrimônio que o pedido de compra registrou.
 */
export function offboardingDrawing(): ProcessDocument {
  return drawingOf({
    lanes: LANES,
    blocks: [
      block({
        id: 'start',
        type: 'start',
        lane: 'people',
        data: { label: 'Início', trigger: 'manual' },
      }),
      block({
        id: 'register',
        type: 'human-task',
        lane: 'people',
        data: {
          label: 'Registrar o desligamento',
          key: 'desligamento',
          dueIn: { amount: 1, unit: 'days' },
          fields: [
            { id: 'nome', label: 'Nome', type: 'text', required: true },
            {
              id: 'ultimo_dia',
              label: 'Último dia',
              type: 'date',
              required: true,
            },
            {
              id: 'motivo',
              label: 'Motivo',
              type: 'choice',
              required: true,
              options: [
                'Pedido do colaborador',
                'Decisão da empresa',
                'Fim de contrato',
              ],
            },
            {
              id: 'patrimonio',
              label: 'Patrimônio do equipamento em uso',
              type: 'text',
              required: false,
            },
          ],
        },
      }),
      block({
        id: 'split',
        type: 'parallel-split',
        lane: 'people',
        data: {
          label: 'Encerrar em paralelo',
          branches: [
            { id: 'access', label: 'Acessos' },
            { id: 'equipment', label: 'Equipamento' },
            { id: 'pay', label: 'Rescisão' },
          ],
        },
      }),
      block({
        id: 'revoke',
        type: 'automated-task',
        lane: 'it',
        data: {
          label: 'Revogar contas e acessos',
          key: 'acessos',
          system: 'Diretório de usuários',
          operation: 'Bloquear o usuário e os sistemas no último dia',
          inputs: 'Nome e último dia',
          outputs: 'Data do bloqueio',
          fields: [
            {
              id: 'bloqueado_em',
              label: 'Bloqueado em',
              type: 'date',
              required: true,
              initial: 'etapas.desligamento.ultimo_dia',
            },
          ],
        },
      }),
      block({
        id: 'collect',
        type: 'task',
        lane: 'it',
        data: {
          label: 'Recolher o equipamento',
          key: 'devolucao',
          description:
            'Confere o equipamento devolvido contra o patrimônio registrado na compra.',
          fields: [
            {
              id: 'patrimonio_devolvido',
              label: 'Patrimônio devolvido',
              type: 'text',
              required: true,
              initial: 'etapas.desligamento.patrimonio',
            },
            {
              id: 'estado',
              label: 'Estado do equipamento',
              type: 'choice',
              required: true,
              options: ['Bom', 'Precisa de reparo', 'Baixa'],
            },
          ],
        },
      }),
      block({
        id: 'settle',
        type: 'human-task',
        lane: 'finance',
        data: {
          label: 'Calcular a rescisão',
          key: 'rescisao',
          dueIn: { amount: 5, unit: 'days' },
          fields: [
            {
              id: 'valor',
              label: 'Valor da rescisão',
              type: 'number',
              required: true,
            },
          ],
        },
      }),
      block({
        id: 'join',
        type: 'parallel-join',
        lane: 'people',
        data: { label: 'Tudo encerrado', pairId: 'split' },
      }),
      block({
        id: 'notify',
        type: 'send-message',
        lane: 'people',
        data: {
          label: 'Comunicar a equipe',
          key: 'comunicado',
          recipient: 'Equipe do colaborador',
          channel: 'in-app',
          content:
            'Hoje é o último dia do colega. Veja quem assume o trabalho.',
        },
      }),
      block({
        id: 'end',
        type: 'end',
        lane: 'people',
        data: { label: 'Desligamento concluído', outcome: 'completed' },
      }),
    ],
    links: [
      link({ source: 'start', target: 'register' }),
      link({ source: 'register', target: 'split' }),
      link({ source: 'split', target: 'revoke', handle: 'access' }),
      link({ source: 'split', target: 'collect', handle: 'equipment' }),
      link({ source: 'split', target: 'settle', handle: 'pay' }),
      link({ source: 'revoke', target: 'join' }),
      link({ source: 'collect', target: 'join' }),
      link({ source: 'settle', target: 'join' }),
      link({ source: 'join', target: 'notify' }),
      link({ source: 'notify', target: 'end' }),
    ],
  });
}
