import type { ReactNode } from 'react';

import { BlockSymbol } from '../block-symbol';
import { nodeNotation } from '../model/block-notation';
import { blockName, kindOf, specOf } from '../model/block-specs';
import type { Declarations } from '../model/declarations';
import type { PortNode } from '../model/ports';

export interface BlockBodyProps {
  readonly node: PortNode;
  readonly children?: ReactNode;
  /** De onde vem o tipo das definições referidas, para o símbolo. */
  readonly declarations?: Declarations;
}

/**
 * O corpo de um bloco do canvas: o símbolo da notação à esquerda e, ao lado, o nome do tipo (quando o bloco tem nome
 * próprio), o nome do bloco e o que mais o tipo mostrar.
 */
export function BlockBody({
  node,
  children,
  declarations,
}: Readonly<BlockBodyProps>) {
  const spec = specOf(kindOf(node));
  const name = blockName(node);

  return (
    <div className="process-block__body">
      <BlockSymbol notation={nodeNotation(node, declarations)} />
      <div className="process-block__text">
        {name === spec.label ? null : (
          <span className="process-block__kind">{spec.label}</span>
        )}
        <strong className="process-block__label">{name}</strong>
        {children}
      </div>
    </div>
  );
}
