import type { ProcessDocument } from '../model/document';
import { block, drawingOf, link } from './drawing-kit';

export const REPORT_NAME = 'Relatório mensal de compras';
export const REPORT_DESCRIPTION =
  'No último dia do mês, consolida as compras pagas, valida os números e envia o relatório à diretoria.';

/**
 * Desenho do relatório mensal: começa por agendamento, sem raias, e a validação recusada leva à correção dos
 * lançamentos e a uma nova consolidação.
 */
export function reportDrawing(): ProcessDocument {
  return drawingOf({
    blocks: [
      block({
        id: 'start',
        type: 'start',
        data: {
          label: 'Último dia do mês',
          trigger: 'schedule',
          schedule: { recurrence: 'monthly', time: '18:00', monthDay: 'last' },
        },
      }),
      block({
        id: 'to-consolidate',
        type: 'merge',
        data: { label: 'Lançamentos prontos' },
      }),
      block({
        id: 'consolidate',
        type: 'automated-task',
        data: {
          label: 'Consolidar as compras do mês',
          key: 'consolidado',
          system: 'Sistema financeiro',
          operation: 'Somar os pedidos de compra pagos no mês',
          inputs: 'Mês de referência',
          outputs: 'Total comprado e número de pedidos',
          fields: [
            {
              id: 'total',
              label: 'Total comprado',
              type: 'number',
              required: true,
            },
            {
              id: 'pedidos',
              label: 'Pedidos pagos',
              type: 'number',
              required: true,
            },
          ],
        },
      }),
      block({
        id: 'validate',
        type: 'approval',
        data: {
          label: 'Validar o relatório',
          key: 'validacao',
          role: 'Financeiro',
          instructions: 'Compare o total com o extrato do mês.',
          dueIn: { amount: 2, unit: 'days' },
          fields: [
            {
              id: 'total_conferido',
              label: 'Total conferido',
              type: 'number',
              required: true,
              initial: 'etapas.consolidado.total',
            },
          ],
        },
      }),
      block({
        id: 'fix',
        type: 'task',
        data: {
          label: 'Corrigir os lançamentos',
          key: 'correcao',
          description: 'Acerta os pedidos que a validação apontou.',
        },
      }),
      block({
        id: 'send',
        type: 'send-message',
        data: {
          label: 'Enviar o relatório à diretoria',
          key: 'envio',
          recipient: 'Diretoria',
          channel: 'email',
          content: 'Segue o relatório de compras do mês, já validado.',
        },
      }),
      block({
        id: 'end',
        type: 'end',
        data: { label: 'Relatório enviado', outcome: 'completed' },
      }),
    ],
    links: [
      link({ source: 'start', target: 'to-consolidate' }),
      link({ source: 'to-consolidate', target: 'consolidate' }),
      link({ source: 'consolidate', target: 'validate' }),
      link({ source: 'validate', target: 'send', handle: 'approved' }),
      link({ source: 'validate', target: 'fix', handle: 'rejected' }),
      link({ source: 'fix', target: 'to-consolidate' }),
      link({ source: 'send', target: 'end' }),
    ],
  });
}
