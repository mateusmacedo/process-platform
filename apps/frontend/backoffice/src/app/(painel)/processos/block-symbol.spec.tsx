import {
  cilBolt,
  cilCheckCircle,
  cilClock,
  cilEnvelopeClosed,
  cilSettings,
  cilUser,
} from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { render } from '@testing-library/react';

import { BlockSymbol } from './block-symbol';
import { type BlockNotation, notationOf } from './model/block-notation';

function symbolFor(notation: BlockNotation): HTMLElement {
  const { container } = render(<BlockSymbol notation={notation} />);
  return container.firstElementChild as HTMLElement;
}

function drawingOf(icon: string[]): string | undefined {
  const { container } = render(<CIcon icon={icon} />);
  return container.querySelector('svg')?.innerHTML;
}

describe('BlockSymbol', () => {
  it('leva a forma e o marcador nas classes, fora do leitor de tela', () => {
    const symbol = symbolFor(notationOf('decision'));

    expect([...symbol.classList]).toEqual([
      'process-symbol',
      'process-symbol--gateway',
      'process-symbol--marker-exclusive',
    ]);
    expect(symbol.getAttribute('aria-hidden')).toBe('true');
  });

  it('marca o evento de borda que não interrompe', () => {
    const notation = { ...notationOf('exception'), interrupting: false };

    expect([...symbolFor(notation).classList]).toContain(
      'process-symbol--non-interrupting',
    );
  });

  it.each([
    ['decision', '×'],
    ['inclusive-split', '○'],
    ['parallel-split', '+'],
    ['loop', '↻'],
    ['for-each', '|||'],
    ['subprocess', '+'],
  ] as const)('desenha o marcador de %s com o sinal %s', (kind, sign) => {
    expect(symbolFor(notationOf(kind)).textContent).toBe(sign);
  });

  it.each([
    ['message', cilEnvelopeClosed],
    ['send', cilEnvelopeClosed],
    ['timer', cilClock],
    ['error', cilBolt],
    ['user', cilUser],
    ['approval', cilCheckCircle],
    ['service', cilSettings],
  ] as const)('desenha o marcador %s com o ícone dele', (marker, icon) => {
    const symbol = symbolFor({ ...notationOf('task'), marker });

    expect(symbol.querySelector('svg')?.innerHTML).toBe(drawingOf(icon));
  });

  it.each([
    ['multiple', 'none'],
    ['multiple-throw', 'currentColor'],
  ] as const)('desenha o pentágono do marcador %s', (marker, fill) => {
    const symbol = symbolFor({ ...notationOf('end'), marker });

    expect(symbol.querySelector('polygon')?.getAttribute('fill')).toBe(fill);
  });

  it.each(['start', 'end', 'task', 'annotation'] as const)(
    'deixa %s sem nada dentro, por não ter marcador',
    (kind) => {
      expect(symbolFor(notationOf(kind)).childNodes).toHaveLength(0);
    },
  );
});

describe('BlockSymbol: escalação e sinal', () => {
  it.each([
    ['escalation', 'none'],
    ['escalation-throw', 'currentColor'],
    ['signal', 'none'],
    ['signal-throw', 'currentColor'],
  ] as const)('desenha %s vazado ou cheio', (marker, fill) => {
    const symbol = symbolFor({ ...notationOf('end'), marker });

    expect(symbol.querySelector('polygon')?.getAttribute('fill')).toBe(fill);
  });
});
