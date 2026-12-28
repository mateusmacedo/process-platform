'use client';

import { createContext, type ReactNode, use } from 'react';

import type { AppConfig } from './app-config';

const AppConfigContext = createContext<Promise<AppConfig> | null>(null);

export interface AppConfigProviderProps {
  /** WHY: uma promessa, e não o valor, para o layout não esperar por ela e a casca das telas continuar pronta. */
  readonly config: Promise<AppConfig>;
  readonly children: ReactNode;
}

export function AppConfigProvider({
  config,
  children,
}: Readonly<AppConfigProviderProps>) {
  return <AppConfigContext value={config}>{children}</AppConfigContext>;
}

/**
 * A configuração pública do painel.
 *
 * NOTE: suspende até ela chegar. Quem a usa fica dentro de um `<Suspense>` próprio e pequeno; sem ele, o build falha,
 * porque a tela inteira deixaria de ser montada com antecedência.
 */
export function useAppConfig(): AppConfig {
  const config = use(AppConfigContext);
  if (config === null) {
    throw new Error('useAppConfig precisa estar dentro do AppConfigProvider.');
  }
  return use(config);
}
