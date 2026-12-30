import { withForbiddenReport } from './forbidden-responses';
import { createHttpClient } from './http-client';
import { PANEL_API_ROUTE, PANEL_API_TIMEOUT_MS } from './panel-api';
import { createPartnerApi } from './partner-api';

/** O cadastro de parceiros de verdade, pelo BFF; a tela recebe outro em teste. */
export const defaultPartnerApi = createPartnerApi(
  withForbiddenReport(
    createHttpClient({
      baseUrl: PANEL_API_ROUTE,
      timeoutMs: PANEL_API_TIMEOUT_MS,
    }),
  ),
);
