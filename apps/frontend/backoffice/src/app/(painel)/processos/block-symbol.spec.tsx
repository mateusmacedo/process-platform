import {
  cilBolt,
  cilCheckCircle,
  cilClock,
  cilEnvelopeClosed,
  cilSettings,
  cilUser,
} from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { render, screen } from '@testing-library/react';

import { BlockMarker, BlockSymbol, markerPlace } from './block-symbol';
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

  it('desenha o losango só nos desvios', () => {
    const diamonds = (['decision', 'loop', 'start', 'task'] as const).map(
      (kind) =>
        symbolFor(notationOf(kind)).querySelector('.process-symbol__diamond'),
    );

    expect(diamonds.map(Boolean)).toEqual([true, true, false, false]);
  });

  it('mostra a dica de quem o usa', () => {
    const { container } = render(
      <BlockSymbol notation={notationOf('exception')} title="Sem resposta" />,
    );

    expect(container.querySelector('.process-symbol')).toBe(
      screen.getByTitle('Sem resposta'),
    );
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
    ['receive', cilEnvelopeClosed],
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

  it('desenha cheio, e não com o ícone vazado, o envelope do lançamento de mensagem', () => {
    const symbol = symbolFor({
      ...notationOf('throw-event'),
      marker: 'message-throw',
    });

    expect(symbol.querySelector('path')?.getAttribute('fill')).toBe(
      'currentColor',
    );
    expect(symbol.querySelector('svg')?.innerHTML).not.toBe(
      drawingOf(cilEnvelopeClosed),
    );
  });

  it.each(['start', 'end', 'task', 'annotation'] as const)(
    'deixa %s sem nada dentro, por não ter marcador',
    (kind) => {
      expect(symbolFor(notationOf(kind)).childNodes).toHaveLength(0);
    },
  );
});

describe('BlockSymbol: decisão por evento', () => {
  it('desenha o losango com o círculo duplo e o pentágono vazado', () => {
    const symbol = symbolFor(notationOf('event-gateway'));

    expect(symbol.querySelector('.process-symbol__diamond')).not.toBeNull();
    expect(symbol.querySelectorAll('circle')).toHaveLength(2);
    expect(symbol.querySelectorAll('polygon')).toHaveLength(1);
    expect(symbol.querySelector('svg')?.getAttribute('fill')).toBe('none');
  });
});

describe('BlockSymbol: término', () => {
  it('desenha o círculo cheio, e não um polígono', () => {
    const symbol = symbolFor({ ...notationOf('end'), marker: 'terminate' });

    expect(symbol.querySelector('circle')?.getAttribute('fill')).toBe(
      'currentColor',
    );
    expect(symbol.querySelector('polygon')).toBeNull();
  });
});

describe('BlockSymbol: erro, escalação e sinal', () => {
  it.each([
    ['error-throw', 'currentColor'],
    ['escalation', 'none'],
    ['escalation-throw', 'currentColor'],
    ['signal', 'none'],
    ['signal-throw', 'currentColor'],
  ] as const)('desenha %s vazado ou cheio', (marker, fill) => {
    const symbol = symbolFor({ ...notationOf('end'), marker });

    expect(symbol.querySelector('polygon')?.getAttribute('fill')).toBe(fill);
  });
});

describe('BlockMarker', () => {
  it('desenha só o marcador, sem a forma', () => {
    const { container } = render(<BlockMarker marker="service" />);

    expect(
      container.querySelector('.process-marker--service svg'),
    ).toBeTruthy();
    expect(container.querySelector('.process-symbol')).toBeNull();
  });

  it('não desenha nada no bloco sem marcador', () => {
    const { container } = render(<BlockMarker marker="none" />);

    expect(container.childNodes).toHaveLength(0);
  });
});

describe('markerPlace', () => {
  it.each([
    ['multi-instance', 'base'],
    ['collapsed', 'base'],
    ['user', 'corner'],
    ['service', 'corner'],
    ['send', 'corner'],
    ['approval', 'corner'],
  ] as const)('põe o marcador %s da atividade em %s', (marker, place) => {
    expect(markerPlace(marker)).toBe(place);
  });
});
