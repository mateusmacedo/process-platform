import { screen } from '@testing-library/react';

import { BLOCK_SPECS, isOutOfFlow } from '../model/block-specs';
import type { BlockData, BlockKind } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import { mockReactFlow } from '../react-flow-test-setup';
import { flatSheet, pageStylesheet, styleRule } from '../stylesheet-test-kit';
import { NODE_ID, partOf, renderNode } from './node-test-kit';

mockReactFlow();

/** Os vinte e dois tipos do fluxo; a Anotação e o Objeto de dados ficam fora dele, cada um com a forma e o teste dele. */
const FLOW_SPECS = BLOCK_SPECS.filter((spec) => !isOutOfFlow(spec.kind));
const EVENTS = FLOW_SPECS.filter((spec) => spec.category === 'events');
const GATEWAYS = FLOW_SPECS.filter((spec) => spec.category === 'gateways');
const ACTIVITIES = FLOW_SPECS.filter((spec) => spec.category === 'activities');

const EVENT_SHAPE = '.process-shape > .process-symbol';
const DIAMOND = '.process-shape .process-symbol__diamond';
const NAME = 'Um nome próprio';

const ERROR: ProcessIssue = {
  key: 'x',
  message: 'O bloco não tem saída.',
  severity: 'error',
  nodeId: NODE_ID,
};

const kindsOf = (specs: typeof BLOCK_SPECS): BlockKind[] =>
  specs.map((spec) => spec.kind);

describe('a forma de cada elemento', () => {
  it('cobre os vinte e dois tipos do fluxo', () => {
    expect(FLOW_SPECS).toHaveLength(22);
  });

  it.each(kindsOf(EVENTS))('desenha %s como círculo, sem losango', (type) => {
    const { container } = renderNode({ type });

    expect(partOf(container, EVENT_SHAPE).className).toMatch(/-event( |$)/);
    expect(container.querySelector(DIAMOND)).toBeNull();
    expect(container.querySelector('.process-activity')).toBeNull();
  });

  it.each(kindsOf(GATEWAYS))(
    'desenha %s como losango, com o marcador dentro',
    (type) => {
      const { container } = renderNode({ type });

      expect(partOf(container, DIAMOND)).toBeTruthy();
      expect(
        partOf(container, `${EVENT_SHAPE} > .process-marker`).textContent,
      ).not.toBe('');
      expect(container.querySelector('.process-activity')).toBeNull();
    },
  );

  it.each(kindsOf(ACTIVITIES))(
    'desenha %s como o retângulo da atividade, que é o próprio bloco',
    (type) => {
      const { container } = renderNode({ type });

      expect(container.firstElementChild?.className).toContain(
        'process-activity',
      );
      expect(container.querySelector('.process-shape')).toBeNull();
    },
  );
});

describe('a caixa e o tamanho da forma', () => {
  it.each([
    ['start', '180px', '64px', '40px'],
    ['decision', '180px', '64px', '56px'],
    ['exception', '40px', '40px', '40px'],
  ] as const)(
    'dá a %s a caixa de %s por %s e a forma de %s',
    (type, width, height, size) => {
      const { container } = renderNode({ type });
      const { style } = partOf(container, '.process-element');

      expect([style.width, style.height]).toEqual([width, height]);
      expect(style.getPropertyValue('--process-shape-width')).toBe(size);
    },
  );

  it('cresce o losango com as saídas, sem mudar a caixa', () => {
    const branches = ['a', 'b', 'c', 'd', 'e'].map((id) => ({
      id,
      label: `Caminho ${id}`,
    }));
    const { container } = renderNode({
      type: 'parallel-split',
      data: { branches },
    });
    const { style } = partOf(container, '.process-element');

    expect(style.getPropertyValue('--process-shape-width')).toBe('80px');
    expect(style.height).toBe('64px');
  });
});

describe('o lugar do nome', () => {
  it.each(['start', 'timer', 'end', 'decision', 'merge'] as const)(
    'deixa o nome de %s ao lado da forma, e não dentro dela',
    (type) => {
      const { container } = renderNode({ type, data: { label: NAME } });
      const shape = partOf(container, '.process-shape');

      expect(shape.contains(screen.getByText(NAME))).toBe(false);
      expect(shape.parentElement?.contains(screen.getByText(NAME))).toBe(true);
    },
  );

  it.each(['task', 'approval', 'subprocess'] as const)(
    'deixa o nome de %s dentro da atividade',
    (type) => {
      const { container } = renderNode({ type, data: { label: NAME } });

      expect(
        partOf(container, '.process-activity').contains(screen.getByText(NAME)),
      ).toBe(true);
    },
  );
});

describe('o tipo e os marcadores da atividade', () => {
  const TYPE = '.process-activity__type';
  const MARKERS = '.process-activity__markers';

  it('não põe marcador nenhum na Etapa', () => {
    const { container } = renderNode({ type: 'task' });

    expect(container.querySelector('.process-marker')).toBeNull();
  });

  it.each([
    ['human-task', 'user'],
    ['approval', 'approval'],
    ['automated-task', 'service'],
    ['send-message', 'send'],
    ['receive-task', 'receive'],
  ] as const)('põe o tipo de %s no canto superior esquerdo', (type, marker) => {
    const { container } = renderNode({ type });

    expect(
      partOf(container, `${TYPE} > .process-marker--${marker} svg`),
    ).toBeTruthy();
    expect(container.querySelector(MARKERS)).toBeNull();
  });

  it('põe as três linhas verticais do Para cada na base', () => {
    const { container } = renderNode({
      type: 'for-each',
      data: { maxConcurrency: 3 },
    });

    expect(
      partOf(container, `${MARKERS} > .process-marker--multi-instance`)
        .textContent,
    ).toBe('|||');
    expect(container.querySelector(TYPE)).toBeNull();
  });

  it('põe na base do subprocesso embutido só o quadrado com o mais', () => {
    const { container } = renderNode({
      type: 'subprocess',
      data: { process: { nodes: [], edges: [] } },
    });
    const markers = partOf(container, MARKERS);

    expect(markers.children).toHaveLength(1);
    expect(partOf(markers, '.process-marker--collapsed').textContent).toBe('+');
    expect(container.querySelector(TYPE)).toBeNull();
    expect(
      container.querySelector('.process-activity--call-activity'),
    ).toBeNull();
  });

  it('mantém o mais na base da chamada de processo, que tem a borda própria', () => {
    const { container } = renderNode({
      type: 'subprocess',
      data: {
        called: { definitionId: 'billing', name: 'Faturamento', version: 2 },
      },
    });

    expect(partOf(container, '.process-activity--call-activity')).toBeTruthy();
    expect(
      partOf(container, `${MARKERS} > .process-marker--collapsed`),
    ).toBeTruthy();
  });
});

describe('o marcador do evento', () => {
  it.each([
    ['Início manual', 'start', { trigger: 'manual' }],
    ['Fim simples', 'end', {}],
  ] as const)('deixa o %s vazio', (_name, type, data) => {
    const { container } = renderNode({ type, data });

    expect(container.querySelector('.process-marker')).toBeNull();
  });

  it.each([
    ['message', 'start', { trigger: 'message' }],
    ['timer', 'start', { trigger: 'schedule' }],
    ['timer', 'timer', {}],
  ] as const)(
    'põe o marcador %s de %s dentro do círculo',
    (marker, type, data) => {
      const { container } = renderNode({ type, data });

      expect(
        partOf(container, `${EVENT_SHAPE} > .process-marker--${marker} svg`),
      ).toBeTruthy();
    },
  );
});

describe('o marcador de problema', () => {
  it('fica junto da forma, com ícone e texto', () => {
    for (const type of ['end', 'decision', 'exception'] as const) {
      const { container } = renderNode({ type, issues: [ERROR] });
      const marker = partOf(
        container,
        '.process-shape > .process-block__issue',
      );

      expect(marker.querySelector('svg')).toBeTruthy();
      expect(marker.textContent).toBe('Problemas: O bloco não tem saída.');
    }
  });
});

describe('a linha de cada forma', () => {
  const NOTATION_SHEET = '_process-notation.scss';
  const SHAPES_SHEET = '_process-shapes.scss';
  let stylesheet: HTMLStyleElement;

  beforeEach(() => {
    stylesheet = pageStylesheet({
      rules: [
        flatSheet(NOTATION_SHEET),
        styleRule({ sheet: SHAPES_SHEET, selector: '.process-activity' }),
        styleRule({
          sheet: SHAPES_SHEET,
          selector: '.process-activity--call-activity',
        }),
      ],
    });
    document.head.append(stylesheet);
  });

  afterEach(() => {
    stylesheet.remove();
  });

  it.each([
    ['start', '1px', 'none'],
    ['wait-event', '1px', 'solid'],
    ['throw-event', '1px', 'solid'],
    ['timer', '1px', 'solid'],
    ['exception', '1px', 'solid'],
    ['end', '3px', 'none'],
  ] as const)(
    'desenha %s com a linha de %s e a segunda linha %s',
    (type, width, second) => {
      const { container } = renderNode({ type });
      const circle = partOf(container, EVENT_SHAPE);
      const line = getComputedStyle(circle);
      const inner = getComputedStyle(circle, '::before');

      expect([line.borderTopStyle, line.borderTopWidth]).toEqual([
        'solid',
        width,
      ]);
      expect(inner.borderTopStyle).toBe(second);
    },
  );

  it('faz a segunda linha do evento intermediário tão fina quanto a primeira', () => {
    const { container } = renderNode({ type: 'timer' });
    const inner = getComputedStyle(partOf(container, EVENT_SHAPE), '::before');

    expect(inner.borderTopWidth).toBe('1px');
  });

  it.each([
    [true, 'solid'],
    [false, 'dashed'],
  ])(
    'com interrupção %s, desenha as duas linhas do evento preso em %s',
    (interrupting, style) => {
      const { container } = renderNode({
        type: 'exception',
        data: { interrupting, eventDefinitions: [{ id: 'd', type: 'timer' }] },
      });
      const circle = partOf(container, EVENT_SHAPE);

      expect(getComputedStyle(circle).borderTopStyle).toBe(style);
      expect(getComputedStyle(circle, '::before').borderTopStyle).toBe(style);
    },
  );

  it('desenha a atividade com a linha fina e só a chamada com a grossa', () => {
    const called = { definitionId: 'billing', name: 'Faturamento', version: 2 };
    const widthOf = (data: Partial<BlockData>) => {
      const { container } = renderNode({ type: 'subprocess', data });
      return getComputedStyle(partOf(container, '.process-activity'))
        .borderTopWidth;
    };

    expect(widthOf({})).toBe('1px');
    expect(widthOf({ called })).toBe('3px');
  });
});
