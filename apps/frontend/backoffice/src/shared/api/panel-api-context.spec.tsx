import { renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';

import { CONFIGURED_PANEL_API, createPanelApi } from './panel-api';
import { PanelApiProvider, usePanelApi } from './panel-api-context';

interface WrapperProps {
  readonly children: ReactNode;
}

describe('usePanelApi', () => {
  it('fora do provider, entrega a API configurada para o painel', () => {
    const { result } = renderHook(() => usePanelApi());

    expect(result.current).toBe(CONFIGURED_PANEL_API);
  });

  it('dentro do provider, entrega a API passada em value', () => {
    const api = createPanelApi();

    const { result } = renderHook(() => usePanelApi(), {
      wrapper: ({ children }: WrapperProps) => (
        <PanelApiProvider value={api}>{children}</PanelApiProvider>
      ),
    });

    expect(result.current).toBe(api);
  });
});
