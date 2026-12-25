import {
  type Connection,
  type FinalConnectionState,
  useReactFlow,
  useReactFlowStoreApi,
} from '@xyflow/react';
import { useState } from 'react';

import { looseEndAnchor } from './edges/anchored-ends';
import { type AnchoredEnd, anchoredConnection } from './model/anchored-edges';
import type { ProcessEdge, ProcessNode } from './process-graph';
import type { ProcessEditorState } from './use-process-editor';

/** O que ligar e religar pelo canvas pede ao editor. */
export type ConnectionCommands = Pick<
  ProcessEditorState,
  'onConnect' | 'onReconnect' | 'onReconnectStart' | 'onReconnectEnd'
>;

/**
 * Ligar e religar guardando o lugar da borda em que a pessoa soltou a ponta. A ponta solta num ponto de ligação fica sem
 * lugar escolhido, e a que não foi movida continua onde estava.
 *
 * NOTE: `reconnecting` é a conexão cuja ponta está sendo movida, e `looseEnd`, a ponta que a pessoa solta: `null` na
 * conexão feita por dois cliques, que não arrasta nenhuma.
 *
 * WHY: o React Flow chama `onConnect` e `onReconnect` só com os pontos de ligação; o lugar sai do estado do arraste, que
 * ele limpa depois dessas chamadas. O lugar vai junto da conexão para ligar e prender serem um passo só do desfazer.
 *
 * WHY: a assinatura posicional dos callbacks é a que o React Flow chama.
 */
export function useAnchoredConnections(editor: ConnectionCommands) {
  const { getViewport } = useReactFlow();
  const { connectionStore } = useReactFlowStoreApi<ProcessNode, ProcessEdge>();
  const [reconnecting, setReconnecting] = useState<ProcessEdge | null>(null);

  function looseEnd(): AnchoredEnd | null {
    const { connection } = connectionStore.getState();
    if (!connection.inProgress) {
      return null;
    }
    const { fromHandle, toNode, toHandle, pointer } = connection;
    return {
      end: fromHandle.type === 'source' ? 'target' : 'source',
      anchor: looseEndAnchor({
        block: toNode,
        handle: toHandle,
        pointer,
        viewport: getViewport(),
      }),
    };
  }

  function onConnect(connection: Connection) {
    const loose = looseEnd();
    if (loose?.anchor === undefined) {
      editor.onConnect(connection);
      return;
    }
    editor.onConnect(anchoredConnection({ connection, ...loose }));
  }

  function onReconnectStart(event: unknown, edge: ProcessEdge) {
    setReconnecting(edge);
    editor.onReconnectStart(event, edge);
  }

  function onReconnect(edge: ProcessEdge, connection: Connection) {
    const loose = looseEnd();
    if (loose === null) {
      editor.onReconnect(edge, connection);
      return;
    }
    const { data } = edge;
    const moved = anchoredConnection({ connection, data, ...loose });
    editor.onReconnect(edge, moved);
  }

  function onReconnectEnd(
    event: unknown,
    edge: ProcessEdge,
    handleType: unknown,
    state: FinalConnectionState,
  ) {
    setReconnecting(null);
    editor.onReconnectEnd(event, edge, handleType, state);
  }

  return {
    reconnecting,
    onConnect,
    onReconnectStart,
    onReconnect,
    onReconnectEnd,
  };
}
