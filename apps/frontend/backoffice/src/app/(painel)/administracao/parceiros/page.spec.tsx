import { render, screen, waitFor } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { apiResponse, sentRequest } from '@/shared/api/api-test-kit';
import { testSession } from '@/shared/process/process-providers-test-kit';
import { ToastProvider } from '@/shared/ui/toast';

import PartnersPage from './page';
import { COMPANY, listedPartners } from './partners-test-kit';

describe('página Parceiros', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('monta o título e lê os parceiros do espaço pelo BFF', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: { items: [COMPANY] } }),
    );
    vi.stubGlobal('fetch', fetchMock);

    render(
      <SessionProvider value={testSession()}>
        <ToastProvider>
          <PartnersPage />
        </ToastProvider>
      </SessionProvider>,
    );

    expect(
      screen.getByRole('heading', { level: 1, name: 'Parceiros' }),
    ).toBeTruthy();
    await waitFor(() => expect(listedPartners()).toHaveLength(1));
    expect(sentRequest(fetchMock.mock.calls[0]).url).toBe(
      '/panel-api/v1/workspaces/w-1/partners',
    );
  });
});
