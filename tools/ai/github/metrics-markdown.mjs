import { round } from './metrics-time.mjs';

export const EMPTY_CELL = '-';
const AXIS_HEADROOM = 1.15;

export function format(value, digits = 1) {
  const rounded = round(value, digits);
  return rounded === null ? EMPTY_CELL : String(rounded);
}

export function table(headers, rows) {
  const row = (cells) => `| ${cells.join(' | ')} |`;
  return [row(headers), row(headers.map(() => '---')), ...rows.map(row)].join(
    '\n',
  );
}

export function bulletList(items) {
  return items.map((item) => `- ${item}`).join('\n');
}

function axisTop(series, ceiling) {
  if (ceiling) return ceiling;
  const highest = Math.max(
    0,
    ...series.flatMap((s) => s.values.map((v) => v ?? 0)),
  );
  return Math.max(1, Math.ceil(highest * AXIS_HEADROOM));
}

/**
 * Gráfico `xychart-beta` do Mermaid em um bloco `mermaid`.
 * NOTE: valor ausente vira 0 (o gráfico não tem lacuna) e, com uma semana só,
 * a linha vira barra, porque o Mermaid não desenha linha de um ponto.
 *
 * @param {{title: string, yTitle: string, labels: string[], series: {kind: 'bar' | 'line', values: (number | null)[]}[], ceiling?: number}} chart
 */
export function xyChart({ title, yTitle, labels, series, ceiling }) {
  const categories = labels.map((label) => `"${label}"`).join(', ');
  const lines = series.map(({ kind, values }) => {
    const drawn = kind === 'line' && labels.length < 2 ? 'bar' : kind;
    const points = values.map((value) => round(value ?? 0, 2)).join(', ');
    return `  ${drawn} [${points}]`;
  });
  return [
    '```mermaid',
    'xychart-beta',
    `  title "${title}"`,
    `  x-axis [${categories}]`,
    `  y-axis "${yTitle}" 0 --> ${axisTop(series, ceiling)}`,
    ...lines,
    '```',
  ].join('\n');
}

export function sourceAndFormula(source, formula) {
  return bulletList([`**Fonte**: ${source}`, `**Fórmula**: ${formula}`]);
}
