'use client';

import { createContext, type ReactNode, useContext } from 'react';

import { CONFIGURED_PANEL_API, type PanelApi } from './panel-api';

// NOTE: o valor padrão é a API configurada, então o painel não precisa montar o provider para as telas a acharem.
const PanelApiContext = createContext<PanelApi>(CONFIGURED_PANEL_API);

export interface PanelApiProviderProps {
  /** A API que as telas de dentro passam a usar. */
  readonly value: PanelApi;
  readonly children: ReactNode;
}

/** Troca a API das telas de dentro, no lugar da configurada. É por aqui que um teste entrega a API simulada. */
export function PanelApiProvider({
  value,
  children,
}: Readonly<PanelApiProviderProps>) {
  return <PanelApiContext value={value}>{children}</PanelApiContext>;
}

/** A API do painel: a configurada ou a que um `PanelApiProvider` entregou. */
export function usePanelApi(): PanelApi {
  return useContext(PanelApiContext);
}
