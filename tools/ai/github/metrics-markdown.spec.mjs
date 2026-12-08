import { describe, expect, it } from 'vitest';

import {
  bulletList,
  format,
  sourceAndFormula,
  table,
  xyChart,
} from './metrics-markdown.mjs';

describe('format', () => {
  it('arredonda e usa o traço para valor ausente', () => {
    expect(format(2.345)).toBe('2.3');
    expect(format(7, 0)).toBe('7');
    expect(format(null)).toBe('-');
  });
});

describe('table e bulletList', () => {
  it('monta a tabela com a linha de separação', () => {
    expect(table(['A', 'B'], [['1', '2']])).toBe(
      '| A | B |\n| --- | --- |\n| 1 | 2 |',
    );
  });

  it('monta a lista de itens e o par fonte e fórmula', () => {
    expect(bulletList(['a', 'b'])).toBe('- a\n- b');
    expect(sourceAndFormula('dados', 'conta')).toBe(
      '- **Fonte**: dados\n- **Fórmula**: conta',
    );
  });
});

describe('xyChart', () => {
  const labels = ['01/12', '08/12'];

  it('escreve o bloco mermaid com barras e linha e o eixo acima do maior valor', () => {
    const chart = xyChart({
      title: 'Entregas',
      yTitle: 'Itens',
      labels,
      series: [
        { kind: 'bar', values: [2, 4] },
        { kind: 'line', values: [1, null] },
      ],
    });

    expect(chart).toBe(
      [
        '```mermaid',
        'xychart-beta',
        '  title "Entregas"',
        '  x-axis ["01/12", "08/12"]',
        '  y-axis "Itens" 0 --> 5',
        '  bar [2, 4]',
        '  line [1, 0]',
        '```',
      ].join('\n'),
    );
  });

  it('usa o teto pedido e mantém o eixo acima de zero com valores nulos', () => {
    const chart = xyChart({
      title: 'Taxa',
      yTitle: '%',
      labels,
      series: [{ kind: 'bar', values: [null, null] }],
      ceiling: 100,
    });
    const empty = xyChart({
      title: 'Vazio',
      yTitle: 'Itens',
      labels,
      series: [{ kind: 'bar', values: [0, 0] }],
    });

    expect(chart).toContain('y-axis "%" 0 --> 100');
    expect(empty).toContain('y-axis "Itens" 0 --> 1');
  });

  it('troca a linha por barra quando há uma semana só', () => {
    const chart = xyChart({
      title: 'Uma semana',
      yTitle: 'Itens',
      labels: ['08/12'],
      series: [{ kind: 'line', values: [3] }],
    });

    expect(chart).toContain('  bar [3]');
    expect(chart).not.toContain('line');
  });
});
