/** A amostra dos specs das interfaces de serviço: a interface "Pedidos", com uma operação por mensagem do processo. */
import {
  MESSAGE_DECLARATIONS,
  MESSAGES_PROCESS_ID,
  type MessagesSeeding,
  RECEIVE_ID,
  seedMessagesProcess,
} from './process-messages';
import type { JsonObject } from './process-service/records';

export const INTERFACE_NAME = 'Pedidos';
export const RECEIVE_OPERATION = { id: 'o-receive', name: 'Receber pedido' };
export const CANCEL_OPERATION = { id: 'o-cancel', name: 'Cancelar pedido' };

export const INTERFACE_DECLARATIONS = {
  ...MESSAGE_DECLARATIONS,
  interfaces: [
    {
      id: 'i-orders',
      name: INTERFACE_NAME,
      operations: [
        { ...RECEIVE_OPERATION, inMessageRef: 'm-order', errorRefs: [] },
        { ...CANCEL_OPERATION, inMessageRef: 'm-cancel', errorRefs: [] },
      ],
    },
  ],
};

interface DocumentWithNodes extends JsonObject {
  readonly graph: {
    readonly nodes: readonly { readonly id: string; readonly data: object }[];
  };
}

/** O desenho com a operação escolhida no bloco que recebe o pedido. */
function withReceiveOperation(document: DocumentWithNodes): JsonObject {
  const nodes = document.graph.nodes.map((node) =>
    node.id === RECEIVE_ID
      ? {
          ...node,
          data: { ...node.data, operationRef: RECEIVE_OPERATION.id },
        }
      : node,
  );
  return { ...document, graph: { ...document.graph, nodes } };
}

/**
 * O processo das mensagens publicado com a interface "Pedidos": "Receber o pedido" tem a operação escolhida, e
 * "Registrar no ERP" fica com a da atividade dele, sem escolha.
 */
export function seedInterfacesProcess(
  worlds: Omit<MessagesSeeding, 'declarations'>,
): void {
  const { processes } = worlds;
  seedMessagesProcess({ ...worlds, declarations: INTERFACE_DECLARATIONS });
  const { id, name, draft } = processes.get(MESSAGES_PROCESS_ID);
  const document = withReceiveOperation(draft.document as DocumentWithNodes);
  processes.seed({ id, name, draft: document, versions: [{ document }] });
}
