import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './process-documents';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed } from './process-service/world';

export const CHILD_CALLER_ID = 'process-parent';
export const CHILD_CALLER_NAME = 'Pedido com filha';
export const CALL_ID = 'call';
export const CALL_STEP = 'Cobrar o pagamento';
export const AFTER_ID = 'close';
export const AFTER_STEP = 'Fechar o pedido';
/** A etapa da filha: o "Processo de exemplo" da base do e2e tem a "Primeira etapa" (`task-1`). */
export const CHILD_STEP = 'Primeira etapa';
/** A saída que o subprocesso declara: vira o campo do formulário da intervenção quando a filha falha. */
export const OUTPUT_KEY = 'recibo';

export type CancelPropagation = 'cancel' | 'let-finish';

/** O processo publicado (versão 1) que o subprocesso chama. */
export interface CalledProcess {
  readonly id: string;
  readonly name: string;
}

export interface ChildCallerParams {
  /** O que acontece com a filha quando a mãe é cancelada; sem ele, o bloco não grava o campo (vale `cancel`). */
  readonly cancelPropagation?: CancelPropagation;
  /** O processo que a filha executa; sem ele, o "Processo de exemplo" da base do e2e. */
  readonly child?: CalledProcess;
}

const EXAMPLE_CHILD: CalledProcess = {
  id: MAIN_PROCESS_ID,
  name: EXAMPLE_PROCESS,
};

function nodesOf({
  cancelPropagation,
  child = EXAMPLE_CHILD,
}: ChildCallerParams): readonly DraftNode[] {
  return [
    startNode({ x: 40, y: 0 }),
    {
      id: CALL_ID,
      type: 'subprocess',
      position: { x: 0, y: 120 },
      data: {
        label: CALL_STEP,
        called: {
          definitionId: child.id,
          name: child.name,
          version: 1,
        },
        dataOutputs: [{ id: 'receipt', key: OUTPUT_KEY, expression: 'saida' }],
        ...(cancelPropagation === undefined ? {} : { cancelPropagation }),
      },
    },
    {
      id: AFTER_ID,
      type: 'task',
      position: { x: 0, y: 260 },
      data: { label: AFTER_STEP },
    },
    endNode({ x: 40, y: 400 }),
  ];
}

/**
 * Início > "Cobrar o pagamento" (subprocesso que chama a versão 1 do "Processo de exemplo", a execução filha) > "Fechar
 * o pedido" > Fim. Publicado na versão 1; o "Processo de exemplo" é o da base do e2e, e o roteiro dele abre a "Primeira
 * etapa" na filha.
 */
export function childCallerProcess(
  params: ChildCallerParams = {},
): ProcessSeed {
  const document = draftDocument({
    nodes: nodesOf(params),
    edges: [
      connect({ source: 'start', target: CALL_ID }),
      connect({ source: CALL_ID, target: AFTER_ID }),
      connect({ source: AFTER_ID, target: 'end' }),
    ],
  });
  return {
    id: CHILD_CALLER_ID,
    name: CHILD_CALLER_NAME,
    draft: document,
    versions: [{ document }],
  };
}
