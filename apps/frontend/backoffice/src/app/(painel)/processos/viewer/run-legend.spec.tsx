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

  it('explica a linha pontilhada dos dados', () => {
    render(<RunLegend />);

    const legend = screen.getByRole('list', { name: 'Legenda do diagrama' });
    const item = within(legend).getByText('Dados').closest('li');

    expect(item?.textContent).toContain('a execução não passa por ela');
    expect(
      item?.querySelector('.process-flow-symbol__line--data'),
    ).toBeTruthy();
  });

  it.each([
    ['Sai', 'conexão que sai do bloco selecionado', 'process-run-legend__out'],
    [
      'Chega',
      'conexão que chega ao bloco selecionado',
      'process-run-legend__in',
    ],
  ])('explica "%s", com a amostra da linha', (tag, meaning, sample) => {
    render(<RunLegend />);

    const legend = screen.getByRole('list', { name: 'Legenda do diagrama' });
    const item = within(legend).getByText(tag).closest('li');

    expect(item?.textContent).toContain(meaning);
    expect(item?.querySelector(`.${sample}`)).toBeTruthy();
  });
});
