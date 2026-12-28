import { act, render, screen } from '@testing-library/react';
import { Suspense } from 'react';

import type { AppConfig } from './app-config';
import { AppConfigProvider, useAppConfig } from './app-config-context';
import { FakeAppConfigProvider, fakeAppConfig } from './app-config-fake';

function PanelName() {
  return <p>{useAppConfig().appName}</p>;
}

describe('useAppConfig', () => {
  it('entrega a configuração a quem está dentro do provedor', () => {
    render(
      <FakeAppConfigProvider config={{ appName: 'Painel do Cliente' }}>
        <PanelName />
      </FakeAppConfigProvider>,
    );

    expect(screen.getByText('Painel do Cliente')).toBeTruthy();
  });

  it('segura só o trecho que a usa enquanto ela não chega', async () => {
    const { promise, resolve } = Promise.withResolvers<AppConfig>();
    await act(async () => {
      render(
        <AppConfigProvider config={promise}>
          <h1>Quadro</h1>
          <Suspense fallback={<p>Carregando</p>}>
            <PanelName />
          </Suspense>
        </AppConfigProvider>,
      );
    });

    expect(screen.getByRole('heading', { name: 'Quadro' })).toBeTruthy();
    expect(screen.getByText('Carregando')).toBeTruthy();

    await act(async () => resolve(fakeAppConfig));

    expect(screen.getByText(fakeAppConfig.appName)).toBeTruthy();
    expect(screen.queryByText('Carregando')).toBeNull();
  });

  it('avisa quem a usa fora do provedor', () => {
    const consoleError = vi
      .spyOn(console, 'error')
      .mockImplementation(() => undefined);
    onTestFinished(() => consoleError.mockRestore());

    expect(() => render(<PanelName />)).toThrow(
      'useAppConfig precisa estar dentro do AppConfigProvider.',
    );
  });
});
