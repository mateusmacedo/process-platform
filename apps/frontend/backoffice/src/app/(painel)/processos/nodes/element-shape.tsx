import type { Position } from '@xyflow/react';
import type { CSSProperties, ReactNode } from 'react';

import { BlockMarker, BlockSymbol, markerPlace } from '../block-symbol';
import { useElementIssues } from '../issues-context';
import { kindOf } from '../model/block-specs';
import type { Declarations } from '../model/declarations';
import { nodeNotation } from '../model/node-notation';
import type { PortNode } from '../model/ports';
import { isRepeated } from '../model/repeated-steps';
import { nominalSize, shapeSize } from '../model/shape-geometry';
import { BlockPorts } from './block-ports';
import { blockClassName, IssueMarker } from './issue-marker';
import { RepetitionMarker } from './repetition-marker';

/** O tamanho da forma, para o CSS pôr em volta dela o que fica do lado de fora: o nome e os selos. */
export function shapeSizeStyle(node: PortNode): CSSProperties {
  const { width, height } = shapeSize(node);
  return {
    '--process-shape-width': `${width}px`,
    '--process-shape-height': `${height}px`,
  } as CSSProperties;
}

export interface ElementShapeProps {
  /** O id do bloco no canvas. */
  readonly id: string;
  readonly node: PortNode;
  /** As classes próprias do tipo. */
  readonly className: string;
  /** A dica ao passar o ponteiro sobre a forma. */
  readonly title?: string;
  /** De onde vem o tipo das definições referidas, para o marcador. */
  readonly declarations?: Declarations;
  /** O lado da saída única; sem ele, embaixo. */
  readonly outputPosition?: Position;
  /** O nome e o que mais vai ao lado da forma. */
  readonly children: ReactNode;
}

/**
 * Um evento, um desvio ou um objeto de dados: a forma do BPMN com o marcador dentro, no centro da caixa do bloco, e o
 * nome ao lado. O marcador de problema e os pontos de ligação ficam na forma.
 *
 * WHY: a caixa tem o tamanho com que as posições foram gravadas e não aparece; assim o centro do elemento é o de sempre.
 */
export function ElementShape(props: Readonly<ElementShapeProps>) {
  const { id, node, className, title, declarations, children } = props;
  const issues = useElementIssues(id);
  const classes = blockClassName({ kind: kindOf(node), issues });

  return (
    <div
      className={`${classes} process-element ${className}`}
      style={{ ...nominalSize(node), ...shapeSizeStyle(node) }}
    >
      {children}
      <div className="process-shape">
        <BlockSymbol
          notation={nodeNotation(node, declarations)}
          title={title}
        />
        <IssueMarker issues={issues} />
        <BlockPorts id={id} node={node} outputPosition={props.outputPosition} />
      </div>
    </div>
  );
}

export interface ActivityShapeProps {
  /** O id do bloco no canvas. */
  readonly id: string;
  readonly node: PortNode;
  /** O nome e o que mais vai dentro da forma. */
  readonly children: ReactNode;
}

/**
 * Uma atividade: o retângulo de cantos arredondados, que é o próprio bloco, com o tipo no canto superior esquerdo, o
 * texto dentro e os marcadores agrupados no centro da base.
 */
export function ActivityShape({
  id,
  node,
  children,
}: Readonly<ActivityShapeProps>) {
  const issues = useElementIssues(id);
  const { shape, marker } = nodeNotation(node);
  const place = marker === 'none' ? 'none' : markerPlace(marker);
  const repetition = isRepeated(node) ? node.data.repetition : undefined;
  const repeated = repetition ? ' process-activity--repeated' : '';
  const classes = blockClassName({ kind: kindOf(node), issues });

  return (
    <div
      className={`${classes} process-activity process-activity--${shape} process-activity--marker-${place}${repeated}`}
    >
      {place === 'corner' ? (
        <span aria-hidden="true" className="process-activity__type">
          <BlockMarker marker={marker} />
        </span>
      ) : null}
      {children}
      {place === 'base' ? (
        <span aria-hidden="true" className="process-activity__markers">
          <BlockMarker marker={marker} />
        </span>
      ) : null}
      {repetition ? <RepetitionMarker mode={repetition.mode} /> : null}
      <IssueMarker issues={issues} />
      <BlockPorts id={id} node={node} />
    </div>
  );
}
