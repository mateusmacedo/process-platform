import type { Point } from '../model/blocks';
import { dataUseOf, type LinkEnds } from '../model/data-links';
import {
  type EdgeAnchor,
  type EdgeAnchors,
  SIDE_MIDDLE,
} from '../model/edge-anchors';
import { type BlockBorder, nearestAnchor } from './anchor-point';
import { borderOf, type DrawnBlock } from './anchored-ends';

function centerOf({ box }: BlockBorder): Point {
  return { x: box.x + box.width / 2, y: box.y + box.height / 2 };
}

interface FacingParams {
  readonly border: BlockBorder;
  readonly other: BlockBorder;
}

/** O meio do lado que está de frente para o outro bloco. */
function facingSide({ border, other }: FacingParams): EdgeAnchor {
  const { anchor } = nearestAnchor({ ...border, point: centerOf(other) });
  return { side: anchor.side, at: SIDE_MIDDLE };
}

/**
 * Onde a ligação de dados toca os dois blocos quando ninguém escolheu o lugar; `undefined` na ligação do fluxo, que fica
 * nos pontos de ligação, e antes de o canvas medir os blocos.
 *
 * WHY: nos pontos de ligação, a linha do dado sairia e chegaria por cima da do fluxo, e as duas pareceriam um caminho.
 */
export function facingAnchors({
  source,
  target,
}: LinkEnds<DrawnBlock>): EdgeAnchors | undefined {
  if (!source || !target || dataUseOf({ source, target }) === undefined) {
    return undefined;
  }
  const sourceBorder = borderOf(source);
  const targetBorder = borderOf(target);
  if (sourceBorder === null || targetBorder === null) {
    return undefined;
  }
  return {
    source: facingSide({ border: sourceBorder, other: targetBorder }),
    target: facingSide({ border: targetBorder, other: sourceBorder }),
  };
}
