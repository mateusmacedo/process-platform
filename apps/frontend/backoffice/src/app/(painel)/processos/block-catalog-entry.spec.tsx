import { render, screen } from '@testing-library/react';

import { BlockCatalogEntry } from './block-catalog-entry';
import { specOf } from './model/block-specs';

describe('BlockCatalogEntry', () => {
  it('mostra o símbolo do tipo, o nome, a dica e o nome em BPMN', () => {
    const { container } = render(<BlockCatalogEntry spec={specOf('timer')} />);

    expect(screen.getByText('Temporizador')).toBeTruthy();
    expect(screen.getByText(specOf('timer').hint)).toBeTruthy();
    expect(
      screen.getByText('BPMN: Evento intermediário de timer'),
    ).toBeTruthy();
    const symbol = container.querySelector('.process-symbol');
    expect(symbol?.getAttribute('aria-hidden')).toBe('true');
    expect(symbol?.className).toContain('process-symbol--intermediate-event');
  });

  it('marca os textos com os identificadores que o controle referencia', () => {
    render(
      <BlockCatalogEntry
        spec={specOf('loop')}
        ids={{ label: 'nome', hint: 'dica', caption: 'legenda' }}
      />,
    );

    expect(screen.getByText('Laço').id).toBe('nome');
    expect(screen.getByText(specOf('loop').hint).id).toBe('dica');
    expect(
      screen.getByText(
        'Próprio da plataforma; no BPMN, o mais próximo é Atividade em laço',
      ).id,
    ).toBe('legenda');
  });
});
