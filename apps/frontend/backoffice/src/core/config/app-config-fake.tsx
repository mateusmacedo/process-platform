import type { ReactNode } from 'react';

import { type AppConfig, AppStage } from './app-config';
import { AppConfigProvider } from './app-config-context';

export const fakeAppConfig: AppConfig = {
  appName: 'Painel de Teste',
  appStage: AppStage.Homolog,
  appVersion: '1.4.0',
  integrationEventsOrigin: null,
};

/**
 * Uma promessa que o React já conhece como cumprida.
 *
 * WHY: com ela o `use` devolve o valor na primeira renderização, e o teste não precisa esperar pela configuração. São
 * os mesmos campos que o React grava na promessa que ele acompanha.
 */
export function settledConfig(config: AppConfig): Promise<AppConfig> {
  return Object.assign(Promise.resolve(config), {
    status: 'fulfilled',
    value: config,
  });
}

interface FakeAppConfigProviderProps {
  readonly config?: Partial<AppConfig>;
  readonly children: ReactNode;
}

/** Só para testes: fornece a configuração sem servidor. */
export function FakeAppConfigProvider({
  config,
  children,
}: Readonly<FakeAppConfigProviderProps>) {
  return (
    <AppConfigProvider config={settledConfig({ ...fakeAppConfig, ...config })}>
      {children}
    </AppConfigProvider>
  );
}
