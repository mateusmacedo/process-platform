import { render, screen } from '@testing-library/react';

import { EdgeProblemTag, ProblemFlowLegend } from './edge-problem';

describe('EdgeProblemTag', () => {
  it('mostra o texto do problema com um ícone que o leitor de tela não lê', () => {
    const { container } = render(
      <EdgeProblemTag>Problema: a saída já tem uma conexão.</EdgeProblemTag>,
    );

    expect(
      screen.getByText('Problema: a saída já tem uma conexão.'),
    ).toBeTruthy();
    expect(container.querySelector('svg')?.getAttribute('aria-hidden')).toBe(
      'true',
    );
  });
});

describe('ProblemFlowLegend', () => {
  it('mostra a linha, a etiqueta e o que ela quer dizer', () => {
    const { container } = render(<ProblemFlowLegend />);

    expect(
      container.querySelector('.process-flow-symbol__line--problem'),
    ).toBeTruthy();
    expect(screen.getByText('Problema')).toBeTruthy();
    expect(
      screen.getByText('conexão que quebra uma regra; a etiqueta diz qual'),
    ).toBeTruthy();
  });
});
