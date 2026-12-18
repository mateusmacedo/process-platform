import { render, screen } from '@testing-library/react';

import { CelVariablesHelp } from './automation-cel-help';

describe('CelVariablesHelp', () => {
  it('lista as variáveis que a condição enxerga, cada uma com a explicação', () => {
    render(<CelVariablesHelp />);

    expect(screen.getByText('Variáveis da condição')).toBeTruthy();
    expect(screen.getAllByRole('listitem')).toHaveLength(14);
    expect(screen.getByText('entrada.evento.causa')).toBeTruthy();
    expect(screen.getByText('entrada.cartao.irmaos.concluidos')).toBeTruthy();
  });

  it('traz o exemplo do pai que segue os filhos', () => {
    render(<CelVariablesHelp />);

    expect(
      screen.getByText(
        'entrada.cartao.pai != "" && entrada.cartao.irmaos.total == entrada.cartao.irmaos.concluidos',
        { exact: false },
      ),
    ).toBeTruthy();
  });
});
