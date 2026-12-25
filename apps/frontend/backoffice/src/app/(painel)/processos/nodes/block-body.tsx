import type { ReactNode } from 'react';

import { blockName, kindOf, specOf } from '../model/block-specs';
import type { PortNode } from '../model/ports';

export interface BlockBodyProps {
  readonly node: PortNode;
  readonly children?: ReactNode;
}

/**
 * O texto de um bloco do canvas: o nome do tipo (quando o bloco tem nome próprio), o nome do bloco e o que mais o tipo
 * mostrar. Na atividade ele fica dentro da forma; no evento e no desvio, ao lado dela.
 */
export function BlockBody({ node, children }: Readonly<BlockBodyProps>) {
  const spec = specOf(kindOf(node));
  const name = blockName(node);

  return (
    <div className="process-block__text">
      {name === spec.label ? null : (
        <span className="process-block__kind">{spec.label}</span>
      )}
      <strong className="process-block__label">{name}</strong>
      {children}
    </div>
  );
}
