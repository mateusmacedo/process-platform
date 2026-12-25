import { render, screen, within } from '@testing-library/react';

import { RunLegend } from './run-legend';

describe('RunLegend', () => {
  it('mostra a barra do caminho padrão e o que ela quer dizer', () => {
    render(<RunLegend />);

    const legend = screen.getByRole('list', { name: 'Legenda do diagrama' });
    const item = within(legend).getByText('Caminho padrão').closest('li');

    expect(item?.textContent).toContain(
      'conexão que segue quando nenhuma condição é atendida',
    );
    expect(item?.querySelector('.process-flow-mark--default')).toBeTruthy();
  });
});
