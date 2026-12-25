import {
  type ConnectionState,
  Handle,
  type HandleType,
  type InternalNode,
  useConnection,
} from '@xyflow/react';
import type { CSSProperties } from 'react';

import { BORDER_REACH } from '../edges/anchor-point';
import { SIDE_POSITION } from '../edges/anchored-ends';
import { useReconnectingEdge } from '../edges/reconnecting-edge-context';
import { INPUT_HANDLE } from '../model/blocks';
import { sourceHandleOf } from '../model/connections';
import { ANCHOR_SIDES, type AnchorSide } from '../model/edge-anchors';
import { inputLimit, outputHandles, type PortNode } from '../model/ports';
import type { ProcessEdge } from '../process-graph';

/** A faixa é um ponto de ligação sem desenho: tira a forma e o lugar que o React Flow dá a ele. */
const INVISIBLE_ZONE: CSSProperties = {
  width: 'auto',
  height: 'auto',
  border: 0,
  borderRadius: 0,
  background: 'transparent',
  transform: 'none',
};

const OUTSIDE = -BORDER_REACH;
const THICKNESS = 2 * BORDER_REACH;

const ZONE_STYLE: Readonly<Record<AnchorSide, CSSProperties>> = {
  top: {
    ...INVISIBLE_ZONE,
    top: OUTSIDE,
    right: OUTSIDE,
    bottom: 'auto',
    left: OUTSIDE,
    height: THICKNESS,
  },
  right: {
    ...INVISIBLE_ZONE,
    top: OUTSIDE,
    right: OUTSIDE,
    bottom: OUTSIDE,
    left: 'auto',
    width: THICKNESS,
  },
  bottom: {
    ...INVISIBLE_ZONE,
    top: 'auto',
    right: OUTSIDE,
    bottom: OUTSIDE,
    left: OUTSIDE,
    height: THICKNESS,
  },
  left: {
    ...INVISIBLE_ZONE,
    top: OUTSIDE,
    right: 'auto',
    bottom: OUTSIDE,
    left: OUTSIDE,
    width: THICKNESS,
  },
};

interface LooseEndParams {
  readonly connection: ConnectionState<InternalNode>;
  readonly blockId: string;
}

/** A ponta que está solta para este bloco receber; `null` quando ninguém liga ou quando o arraste parte dele. */
function looseEndFor({
  connection,
  blockId,
}: LooseEndParams): HandleType | null {
  if (!connection.inProgress || connection.fromNode.id === blockId) {
    return null;
  }
  return connection.fromHandle.type === 'source' ? 'target' : 'source';
}

export interface BorderZonesProps {
  readonly id: string;
  readonly node: PortNode;
}

interface ZoneHandleParams extends BorderZonesProps {
  readonly end: HandleType;
  readonly reconnecting: ProcessEdge | null;
}

/**
 * O ponto de ligação que a borda representa: a entrada; a saída única; ou, na conexão que já sai deste bloco, a saída
 * dela. `undefined` quando a borda não diz qual saída é, e aí só os pontos com nome aceitam a ponta.
 */
function zoneHandle(params: ZoneHandleParams): string | undefined {
  const { id, node, end, reconnecting } = params;
  if (end === 'target') {
    return inputLimit(node) === 'none' ? undefined : INPUT_HANDLE;
  }
  if (reconnecting?.source === id) {
    return sourceHandleOf(reconnecting);
  }
  const outputs = outputHandles(node);
  return outputs.length === 1 ? outputs[0] : undefined;
}

/**
 * A borda inteira do bloco como lugar de soltar a ponta de uma conexão, só enquanto alguém arrasta uma. Quem solta liga
 * no ponto de ligação que ela representa, e o canvas guarda o lugar escolhido.
 *
 * WHY: as faixas somem fora do arraste para não tirar da borda o clique que seleciona e move o bloco, e o leitor de tela
 * não as anuncia porque elas repetem os pontos com nome; pelo teclado, o lugar se escolhe nas propriedades da conexão.
 */
export function BorderZones({ id, node }: Readonly<BorderZonesProps>) {
  const end = useConnection((connection) =>
    looseEndFor({ connection, blockId: id }),
  );
  const reconnecting = useReconnectingEdge();
  if (end === null) {
    return null;
  }
  const handle = zoneHandle({ id, node, end, reconnecting });
  if (handle === undefined) {
    return null;
  }
  return ANCHOR_SIDES.map((side) => (
    <Handle
      key={side}
      type={end}
      position={SIDE_POSITION[side]}
      id={handle}
      isConnectableStart={false}
      style={ZONE_STYLE[side]}
      aria-hidden="true"
      data-border-side={side}
    />
  ));
}
