import {
  cilBolt,
  cilCheckCircle,
  cilClock,
  cilEnvelopeClosed,
  cilSettings,
  cilUser,
} from '@coreui/icons';
import CIcon from '@coreui/icons-react';

import type { BlockNotation, NotationMarker } from './model/block-notation';

const MARKER_ICON: Readonly<Partial<Record<NotationMarker, string[]>>> = {
  message: cilEnvelopeClosed,
  send: cilEnvelopeClosed,
  timer: cilClock,
  error: cilBolt,
  user: cilUser,
  approval: cilCheckCircle,
  service: cilSettings,
};

const MARKER_SIGN: Readonly<Partial<Record<NotationMarker, string>>> = {
  'multi-instance': '|||',
  collapsed: '+',
  exclusive: '×',
  inclusive: '○',
  parallel: '+',
  loop: '↻',
};

function symbolClassName(notation: BlockNotation): string {
  const classNames = [
    'process-symbol',
    `process-symbol--${notation.shape}`,
    `process-symbol--marker-${notation.marker}`,
  ];
  if (!notation.interrupting) {
    classNames.push('process-symbol--non-interrupting');
  }
  return classNames.join(' ');
}

function markerContent(marker: NotationMarker) {
  const icon = MARKER_ICON[marker];
  if (icon) {
    return <CIcon icon={icon} />;
  }
  return MARKER_SIGN[marker] ?? null;
}

export interface BlockSymbolProps {
  readonly notation: BlockNotation;
}

/**
 * O símbolo de um bloco na notação inspirada em BPMN: a forma do elemento com o marcador dentro. É decorativo, porque o
 * nome do bloco, ao lado, já diz o que ele é.
 */
export function BlockSymbol({ notation }: Readonly<BlockSymbolProps>) {
  return (
    <span aria-hidden="true" className={symbolClassName(notation)}>
      {markerContent(notation.marker)}
    </span>
  );
}
