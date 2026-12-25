import { Position } from '@xyflow/react';
import { type RefObject, useLayoutEffect, useRef } from 'react';

import type { Point } from '../model/blocks';
import type { EdgeEnd } from '../model/edge-anchors';
import type { EndSpot } from './anchored-ends';
import type { LineBetweenParams } from './use-edge-line';

/** Para que lado do bloco fica a alça de cada posição. */
const AWAY_FROM_BLOCK: Readonly<Record<Position, Point>> = {
  [Position.Top]: { x: 0, y: -1 },
  [Position.Right]: { x: 1, y: 0 },
  [Position.Bottom]: { x: 0, y: 1 },
  [Position.Left]: { x: -1, y: 0 },
};

interface PlaceGripParams {
  readonly line: SVGGElement;
  readonly end: EdgeEnd;
  readonly spot: EndSpot;
}

function placeGrip({ line, end, spot }: PlaceGripParams): void {
  const grip = line
    .closest('.react-flow__edge')
    ?.querySelector(`.react-flow__edgeupdater-${end}`);
  if (!grip) {
    return;
  }
  const radius = Number(grip.getAttribute('r'));
  const away = AWAY_FROM_BLOCK[spot.position];
  grip.setAttribute('cx', String(spot.x + away.x * radius));
  grip.setAttribute('cy', String(spot.y + away.y * radius));
}

/**
 * Leva as alças com que se arrasta cada ponta da conexão até onde a linha toca o bloco. Devolve a referência do grupo da
 * linha.
 *
 * WHY: o React Flow desenha as alças no ponto de ligação e não tem opção para mudá-las de lugar; sem isto, a ponta presa
 * em outro lugar da borda não teria onde ser pega. O efeito roda a cada desenho porque o React Flow recoloca a alça
 * quando o ponto de ligação anda.
 */
export function useReconnectGrips({
  source,
  target,
}: LineBetweenParams): RefObject<SVGGElement | null> {
  const lineRef = useRef<SVGGElement>(null);
  useLayoutEffect(() => {
    const line = lineRef.current;
    if (line) {
      placeGrip({ line, end: 'source', spot: source });
      placeGrip({ line, end: 'target', spot: target });
    }
  });
  return lineRef;
}
