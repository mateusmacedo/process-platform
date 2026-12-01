import type { BlockData } from '../model/blocks';
import { block, innerProcessOf, link } from './drawing-kit';

/**
 * Subprocesso de pagamento do pedido de compra: recebe o fornecedor e o valor fechado na cotação e devolve o número
 * da ordem de pagamento.
 */
export function paymentBlockData(): BlockData {
  return {
    label: 'Pagamento',
    key: 'pagamento',
    description: 'Paga o fornecedor escolhido na cotação.',
    goal: 'Fornecedor pago e comprovante conferido.',
    dataInputs: [
      {
        id: 'in-supplier',
        key: 'fornecedor',
        expression: 'etapas.cotacoes.fornecedor',
      },
      {
        id: 'in-amount',
        key: 'valor',
        expression: 'etapas.cotacoes.valor_fechado',
      },
    ],
    dataOutputs: [
      { id: 'out-order', key: 'ordem', expression: 'etapas.ordem.numero' },
    ],
    process: innerProcessOf({
      blocks: [
        block({ id: 'pay-start', type: 'start', data: { label: 'Início' } }),
        block({
          id: 'pay-order',
          type: 'automated-task',
          data: {
            label: 'Emitir a ordem de pagamento',
            key: 'ordem',
            system: 'Sistema financeiro',
            operation: 'Criar a ordem de pagamento do fornecedor',
            inputs: 'Fornecedor e valor fechado na cotação',
            outputs: 'Número da ordem e valor pago',
            fields: [
              {
                id: 'numero',
                label: 'Número da ordem',
                type: 'text',
                required: true,
              },
              {
                id: 'valor_pago',
                label: 'Valor pago',
                type: 'number',
                required: true,
                initial: 'entrada.valor',
              },
            ],
          },
        }),
        block({
          id: 'pay-check',
          type: 'human-task',
          data: {
            label: 'Conferir o comprovante',
            key: 'conferencia',
            role: 'Financeiro',
            instructions:
              'Confira se o comprovante traz o fornecedor e o valor da ordem.',
            dueIn: { amount: 1, unit: 'days' },
            fields: [
              {
                id: 'conferido',
                label: 'Comprovante conferido',
                type: 'checkbox',
                required: true,
              },
            ],
          },
        }),
        block({
          id: 'pay-end',
          type: 'end',
          data: { label: 'Pago', outcome: 'completed' },
        }),
      ],
      links: [
        link({ source: 'pay-start', target: 'pay-order' }),
        link({ source: 'pay-order', target: 'pay-check' }),
        link({ source: 'pay-check', target: 'pay-end' }),
      ],
    }),
  };
}
