import { type NodeProps, Position } from '@xyflow/react';
import type { CSSProperties } from 'react';

import { useDeclarations } from '../declarations-context';
import { blockName, kindOf, specOf } from '../model/block-specs';
import type { Declarations } from '../model/declarations';
import { exceptionTriggerText } from '../model/exceptions';
import type { PortNode } from '../model/ports';
import type { ProcessNode } from '../process-graph';
import { BlockBody } from './block-body';
import { ElementShape } from './element-shape';
import { useExceptionLink } from './exception-links-context';
import { nodeDetail } from './node-details';

interface ExceptionNodeProps {
  readonly id: string;
  readonly node: PortNode;
  readonly declarations: Declarations;
  /** O lado da atividade em que o evento está, por onde a ligação sai; o solto usa o de baixo. */
  readonly side?: Position;
}

/**
 * O Evento de borda: um círculo preso à borda da atividade, em traço contínuo quando a interrompe e tracejado quando
 * abre um caminho a mais sem interromper. Ao lado do círculo vão o nome dele e o gatilho, e os eventos de borda da mesma
 * etapa empilham os rótulos em vez de cobri-los.
 *
 * NOTE: a posição do rótulo sai do CSS, que só precisa saber em que lado e em que lugar da fila o evento está.
 */
function ExceptionNode({
  id,
  node,
  declarations,
  side = Position.Bottom,
}: Readonly<ExceptionNodeProps>) {
  const link = useExceptionLink(id);
  const { data } = node;
  const name = blockName(node);
  const mode =
    data.interrupting === false ? 'non-interrupting' : 'interrupting';
  const slot = { '--exception-slot': link?.slot ?? 0 } as CSSProperties;

  return (
    <ElementShape
      id={id}
      node={node}
      className={`process-exception process-exception--${mode} process-exception--${side}`}
      title={link ? `${name}, preso a ${link.ownerName}` : name}
      declarations={declarations}
      outputPosition={side}
    >
      <span className="process-exception__caption" style={slot}>
        <span className="visually-hidden">{`${specOf('exception').label}: `}</span>
        <strong>{name}</strong>
        <span>{exceptionTriggerText({ data, declarations })}</span>
      </span>
    </ElementShape>
  );
}

/**
 * Início, Fim, os eventos intermediários (Aguardar evento, Lançar evento e Temporizador) e o Evento de borda: o círculo
 * do BPMN com o marcador dentro e, ao lado, o tipo, o nome e o detalhe.
 */
export function EventNode({
  id,
  type,
  data,
  sourcePosition,
}: NodeProps<ProcessNode>) {
  const kind = kindOf({ type });
  const declarations = useDeclarations();
  const node: PortNode = { type: kind, data };

  if (kind === 'exception') {
    return (
      <ExceptionNode
        id={id}
        node={node}
        declarations={declarations}
        side={sourcePosition}
      />
    );
  }

  const detail = nodeDetail({ ...node, declarations });
  return (
    <ElementShape
      id={id}
      node={node}
      className="process-event"
      declarations={declarations}
    >
      <BlockBody node={node}>
        {detail ? (
          <span className="process-block__description">{detail}</span>
        ) : null}
      </BlockBody>
    </ElementShape>
  );
}
