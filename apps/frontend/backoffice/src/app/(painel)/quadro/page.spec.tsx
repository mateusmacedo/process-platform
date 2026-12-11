import { render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  panelApiOf,
  testSession,
} from '@/shared/process/process-providers-test-kit';

import BoardPage, { metadata } from './page';

describe('BoardPage', () => {
  it('mostra o título e, sem espaço de trabalho ativo, pede para escolher um', () => {
    render(
      <SessionProvider value={testSession(null)}>
        <PanelApiProvider value={panelApiOf(fakeProcessApi())}>
          <BoardPage />
        </PanelApiProvider>
      </SessionProvider>,
    );

    expect(
      screen.getByRole('heading', { level: 1, name: 'Quadro' }),
    ).toBeTruthy();
    expect(screen.getByText('Beta')).toBeTruthy();
    expect(screen.getByRole('status').textContent).toBe(
      'Escolha um espaço de trabalho para ver os quadros.',
    );
    expect(screen.queryByRole('region')).toBeNull();
  });

  it('define o título da aba', () => {
    expect(metadata.title).toBe('Quadro');
  });
});
