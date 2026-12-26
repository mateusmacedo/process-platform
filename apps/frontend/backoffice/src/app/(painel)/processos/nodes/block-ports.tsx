import {
  Handle,
  Position,
  useNodeConnections,
  useUpdateNodeInternals,
} from '@xyflow/react';
import { type CSSProperties, Fragment, useEffect, useRef } from 'react';

import { kindOf, specOf } from '../model/block-specs';
import { INPUT_HANDLE } from '../model/blocks';
import {
  inputPortLabel,
  outputPortLabel,
  outputPorts,
  type PortNode,
} from '../model/ports';
import {
  type OutputPlace,
  type PlacedOutput,
  placedOutputs,
} from '../model/shape-geometry';
import { BorderZones } from './border-zones';

function percent(fraction: number): string {
  return `${fraction * 100}%`;
}

function spotStyle({ x, y }: OutputPlace): CSSProperties {
  return { left: percent(x), top: percent(y) };
}

interface LooseNameProps extends PlacedOutput {
  /** O id do bloco no canvas. */
  readonly id: string;
}

/** O nome da saída ao lado do ponto dela, só enquanto nada sai por ele: depois, quem mostra o nome é a conexão. */
function LooseName({ id, port, place }: Readonly<LooseNameProps>) {
  const connections = useNodeConnections({
    id,
    handleType: 'source',
    handleId: port.id,
  });
  if (port.label === undefined || connections.length > 0) {
    return null;
  }
  return (
    <span
      className={`process-port-name process-port-name--${place.nameSide}`}
      style={spotStyle(place)}
    >
      {port.label}
    </span>
  );
}

export interface BlockPortsProps {
  readonly id: string;
  readonly node: PortNode;
  /** O lado da saída única; sem ele, embaixo. Quem o troca avisa o React Flow pelo `sourcePosition` do bloco. */
  readonly outputPosition?: Position;
}

/**
 * Saídas com nome (ramos, desfechos da espera, pareceres da aprovação, prazo expirado), distribuídas na borda de baixo
 * da forma; a saída normal da tarefa humana com prazo não tem nome.
 */
function NamedOutputs({ id, node }: Readonly<BlockPortsProps>) {
  return placedOutputs(node).map(({ port, place }) => (
    <Fragment key={port.id}>
      <Handle
        type="source"
        position={Position.Bottom}
        id={port.id}
        style={{
          ...spotStyle(place),
          bottom: 'auto',
          transform: 'translate(-50%, -50%)',
        }}
        aria-label={outputPortLabel({ node, port })}
      />
      <LooseName id={id} port={port} place={place} />
    </Fragment>
  ));
}

/**
 * Pontos de entrada e saída do bloco conforme o tipo, na borda da forma; o React Flow é avisado quando as saídas mudam.
 * O tipo de saída única que ganha a saída "Prazo expirado" passa a mostrar as saídas com nome. Durante o arraste de uma
 * conexão, a borda inteira aceita a ponta.
 *
 * WHY: na montagem quem mede é o próprio React Flow, todos os blocos juntos; avisar aqui, bloco a bloco, o faria
 * enquadrar o canvas só com o primeiro medido.
 *
 * NOTE: as faixas da borda vêm depois dos pontos porque repetem o id deles, e o React Flow usa o primeiro que acha.
 */
export function BlockPorts({
  id,
  node,
  outputPosition = Position.Bottom,
}: Readonly<BlockPortsProps>) {
  const spec = specOf(kindOf(node));
  const ports = outputPorts(node);
  const portIds = ports.map((port) => port.id).join(' ');
  const updateNodeInternals = useUpdateNodeInternals();
  const [single] = ports;
  const isSingle =
    spec.output === 'single' && single !== undefined && ports.length === 1;

  const measuredPorts = useRef(portIds);

  useEffect(() => {
    if (measuredPorts.current === portIds) {
      return;
    }
    measuredPorts.current = portIds;
    updateNodeInternals(id);
  }, [id, portIds, updateNodeInternals]);

  return (
    <>
      {spec.input === 'none' ? null : (
        <Handle
          type="target"
          position={Position.Top}
          id={INPUT_HANDLE}
          aria-label={inputPortLabel(node)}
        />
      )}
      {isSingle ? (
        <Handle
          type="source"
          position={outputPosition}
          id={single.id}
          aria-label={outputPortLabel({ node, port: single })}
        />
      ) : null}
      {!isSingle && ports.length > 0 ? (
        <NamedOutputs id={id} node={node} />
      ) : null}
      <BorderZones id={id} node={node} />
    </>
  );
}
