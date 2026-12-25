/** Quanto da folha precisa ficar ocupado para o corte recuar e não partir um bloco. */
const MIN_SHEET_USE = 0.5;

/** Um intervalo de um eixo que o corte da folha não deveria atravessar. */
export interface Span {
  readonly start: number;
  readonly end: number;
}

interface SpanAcrossParams {
  readonly spans: readonly Span[];
  readonly position: number;
}

function spanAcross({ spans, position }: SpanAcrossParams): Span | undefined {
  return spans.find((span) => span.start < position && position < span.end);
}

interface FreePositionParams {
  readonly from: number;
  readonly limit: number;
  readonly spans: readonly Span[];
}

/** O último ponto até o limite que não atravessa nenhum intervalo; `undefined` quando a folha ficaria vazia demais. */
function freePosition({
  from,
  limit,
  spans,
}: FreePositionParams): number | undefined {
  let position = limit;
  let crossed = spanAcross({ spans, position });
  while (crossed !== undefined) {
    position = crossed.start;
    crossed = spanAcross({ spans, position });
  }
  const used = (position - from) / (limit - from);
  return used >= MIN_SHEET_USE ? position : undefined;
}

export interface AxisCutsParams {
  readonly start: number;
  readonly end: number;
  /** Quanto do desenho cabe numa folha, neste eixo. */
  readonly size: number;
  /** O que o corte evita, do mais exigente ao menos: vale o primeiro que deixa a folha ocupada. */
  readonly avoided: readonly (readonly Span[])[];
}

function nextCut({ start, size, avoided }: AxisCutsParams): number {
  const limit = start + size;
  for (const spans of avoided) {
    const position = freePosition({ from: start, limit, spans });
    if (position !== undefined) {
      return position;
    }
  }
  return limit;
}

/** Onde o desenho se divide num eixo, com o começo e o fim. */
export function axisCuts(params: AxisCutsParams): Span[] {
  const { end, size } = params;
  const pieces: Span[] = [];
  let { start } = params;
  while (end - start > size) {
    const cut = nextCut({ ...params, start });
    pieces.push({ start, end: cut });
    start = cut;
  }
  pieces.push({ start, end });
  return pieces;
}
