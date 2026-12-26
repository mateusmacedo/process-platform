/** A amostra da chamada com dados: o "Pagamento", que lê o valor mandado por quem o chama. */
import { connect, draftDocument, endNode, startNode } from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const PAYMENT_PROCESS_ID = 'process-payment';
export const PAYMENT_PROCESS = 'Pagamento';
/** O dado que o "Pagamento" lê da chamada, como `entrada.valor`. */
export const AMOUNT_INPUT = 'valor';
export const PAYMENT_STEP = 'Registrar o pagamento';
/** O endereço da etapa do "Pagamento", para o roteiro da execução filha. */
export const PAYMENT_STEP_ID = 'pay';

/** Início > "Registrar o pagamento", cujo assunto traz o valor da chamada > Fim, publicado na versão 1. */
export function paymentProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: [
      startNode({ x: 40, y: 0 }),
      {
        id: PAYMENT_STEP_ID,
        type: 'task',
        position: { x: 0, y: 120 },
        data: {
          label: PAYMENT_STEP,
          subject: `"Pagar " + string(entrada.${AMOUNT_INPUT})`,
        },
      },
      endNode({ x: 40, y: 260 }),
    ],
    edges: [
      connect({ source: 'start', target: PAYMENT_STEP_ID }),
      connect({ source: PAYMENT_STEP_ID, target: 'end' }),
    ],
  });
  return {
    id: PAYMENT_PROCESS_ID,
    name: PAYMENT_PROCESS,
    draft: document,
    versions: [{ document }],
  };
}
