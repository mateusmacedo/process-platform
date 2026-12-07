import { render, screen } from '@testing-library/react';

import { PANEL_API_OFF_MESSAGE } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import BoardPage, { metadata } from './page';

describe('BoardPage', () => {
  it('mostra o título e, com a API do painel desligada, diz que os quadros precisam dela', () => {
    render(
      <PanelApiProvider value={null}>
        <BoardPage />
      </PanelApiProvider>,
    );

    expect(
      screen.getByRole('heading', { level: 1, name: 'Quadro' }),
    ).toBeTruthy();
    expect(screen.getByText('Beta')).toBeTruthy();
    expect(screen.getByRole('status').textContent).toBe(PANEL_API_OFF_MESSAGE);
    expect(screen.queryByRole('region')).toBeNull();
  });

  it('define o título da aba', () => {
    expect(metadata.title).toBe('Quadro');
  });
});
