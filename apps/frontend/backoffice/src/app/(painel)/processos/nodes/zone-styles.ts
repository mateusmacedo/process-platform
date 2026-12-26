import type { CSSProperties } from 'react';

import { BORDER_REACH } from '../edges/anchor-point';
import type { AnchorSide } from '../model/edge-anchors';
import type { ElementFigure } from '../model/shape-geometry';

type ZoneStyles = Readonly<Record<AnchorSide, CSSProperties>>;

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

/** A forma inteira e o que a borda alcança em volta dela. */
const AROUND: CSSProperties = {
  ...INVISIBLE_ZONE,
  top: OUTSIDE,
  right: OUTSIDE,
  bottom: OUTSIDE,
  left: OUTSIDE,
};

/** Uma faixa reta sobre cada lado do retângulo. */
const RECTANGLE_ZONES: ZoneStyles = {
  top: { ...AROUND, bottom: 'auto', height: THICKNESS },
  right: { ...AROUND, left: 'auto', width: THICKNESS },
  bottom: { ...AROUND, top: 'auto', height: THICKNESS },
  left: { ...AROUND, right: 'auto', width: THICKNESS },
};

const MIDDLE = '50%';
const ROUND = '9999px';

/** Metade do círculo de cada lado. O canto arredondado deixa de fora o que está longe da circunferência. */
const CIRCLE_ZONES: ZoneStyles = {
  top: {
    ...AROUND,
    bottom: MIDDLE,
    borderRadius: `${ROUND} ${ROUND} 0 0`,
  },
  right: {
    ...AROUND,
    left: MIDDLE,
    borderRadius: `0 ${ROUND} ${ROUND} 0`,
  },
  bottom: {
    ...AROUND,
    top: MIDDLE,
    borderRadius: `0 0 ${ROUND} ${ROUND}`,
  },
  left: {
    ...AROUND,
    right: MIDDLE,
    borderRadius: `${ROUND} 0 0 ${ROUND}`,
  },
};

/** A metade do losango de cada lado: um triângulo em volta do vértice dele. */
const DIAMOND_ZONES: ZoneStyles = {
  top: { ...AROUND, clipPath: 'polygon(0 50%, 50% 0, 100% 50%)' },
  right: { ...AROUND, clipPath: 'polygon(50% 0, 100% 50%, 50% 100%)' },
  bottom: { ...AROUND, clipPath: 'polygon(100% 50%, 50% 100%, 0 50%)' },
  left: { ...AROUND, clipPath: 'polygon(50% 100%, 0 50%, 50% 0)' },
};

/** A metade da folha de cada lado, sem canto arredondado. */
const SHEET_ZONES: ZoneStyles = {
  top: { ...AROUND, bottom: MIDDLE },
  right: { ...AROUND, left: MIDDLE },
  bottom: { ...AROUND, top: MIDDLE },
  left: { ...AROUND, right: MIDDLE },
};

/**
 * O estilo da faixa de cada lado, por figura: ela acompanha a borda da forma, e não a da caixa do bloco.
 *
 * WHY: o círculo, o losango e a folha são cobertos por inteiro, e não só na borda, porque neles a ponta solta no meio
 * ficaria ao alcance de um ponto de saída, e o canvas recusaria a ligação.
 *
 * NOTE: as faixas vizinhas se encontram ou se sobrepõem nos cantos, para a borda não ter um ponto que recuse a ponta.
 */
export const ZONE_STYLES: Readonly<Record<ElementFigure, ZoneStyles>> = {
  rectangle: RECTANGLE_ZONES,
  circle: CIRCLE_ZONES,
  diamond: DIAMOND_ZONES,
  sheet: SHEET_ZONES,
};
