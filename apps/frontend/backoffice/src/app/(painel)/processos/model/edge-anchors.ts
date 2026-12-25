import { isRecord } from '@/shared/process/stored-values';

/** Lado do bloco em que a ponta de uma conexão se prende. */
export type AnchorSide = 'top' | 'right' | 'bottom' | 'left';

/** A ponta da conexão: a que sai da origem ou a que chega ao destino. */
export type EdgeEnd = 'source' | 'target';

/** Um ponto da borda: o lado e a posição nele, de 0 a 1, da esquerda para a direita ou de cima para baixo. */
export interface EdgeAnchor {
  readonly side: AnchorSide;
  readonly at: number;
}

/**
 * Onde quem modela prendeu cada ponta. A ponta sem âncora fica no ponto de ligação do bloco.
 *
 * NOTE: é apresentação, como a posição do bloco: o motor não a lê, e ela não muda a versão publicada.
 */
export interface EdgeAnchors {
  readonly source?: EdgeAnchor;
  readonly target?: EdgeAnchor;
}

export const ANCHOR_SIDES: readonly AnchorSide[] = [
  'top',
  'right',
  'bottom',
  'left',
];

/** O meio do lado: onde a ponta entra quando a pessoa escolhe só o lado. */
export const SIDE_MIDDLE = 0.5;

const EDGE_ENDS: readonly EdgeEnd[] = ['source', 'target'];

const KNOWN_SIDES: ReadonlySet<unknown> = new Set(ANCHOR_SIDES);

/** Partes em que o lado se divide: a posição é gravada em centésimos, a mesma precisão do campo em porcentagem. */
const POSITION_STEPS = 100;

/** A âncora com a posição dentro do lado e em centésimos. */
export function normalizedAnchor({ side, at }: EdgeAnchor): EdgeAnchor {
  const inside = Math.min(1, Math.max(0, at));
  return { side, at: Math.round(inside * POSITION_STEPS) / POSITION_STEPS };
}

export interface AnchorChange {
  readonly anchors: EdgeAnchors | undefined;
  readonly end: EdgeEnd;
  /** Sem ela, a ponta volta ao ponto de ligação do bloco. */
  readonly anchor: EdgeAnchor | undefined;
}

/** As âncoras com uma das pontas trocada, sempre na mesma ordem; `undefined` quando nenhuma ponta fica presa. */
export function withAnchor(change: AnchorChange): EdgeAnchors | undefined {
  const { anchors, end, anchor } = change;
  const { source, target }: EdgeAnchors = { ...anchors, [end]: anchor };
  if (source === undefined && target === undefined) {
    return undefined;
  }
  return {
    ...(source === undefined ? {} : { source }),
    ...(target === undefined ? {} : { target }),
  };
}

function isAnchor(value: unknown): value is EdgeAnchor {
  return (
    isRecord(value) &&
    KNOWN_SIDES.has(value.side) &&
    typeof value.at === 'number' &&
    value.at >= 0 &&
    value.at <= 1
  );
}

export interface AnchorsReading {
  readonly anchors: EdgeAnchors | undefined;
  /** Quantos valores vieram fora da regra e saíram. */
  readonly adjusted: number;
}

/**
 * Lê as âncoras de um rascunho ou de uma versão. A ponta ilegível volta ao ponto de ligação do bloco e entra na conta
 * dos ajustes; a outra fica.
 */
export function readAnchors(value: unknown): AnchorsReading {
  if (value === undefined) {
    return { anchors: undefined, adjusted: 0 };
  }
  if (!isRecord(value)) {
    return { anchors: undefined, adjusted: 1 };
  }
  let anchors: EdgeAnchors | undefined;
  let adjusted = 0;
  for (const end of EDGE_ENDS) {
    const anchor = value[end];
    if (isAnchor(anchor)) {
      const { side, at } = anchor;
      anchors = withAnchor({ anchors, end, anchor: { side, at } });
    } else if (anchor !== undefined) {
      adjusted += 1;
    }
  }
  return { anchors, adjusted };
}
