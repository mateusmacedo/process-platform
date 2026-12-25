import { createHttpClient } from '@/shared/api/http-client';
import { PANEL_API_ROUTE, PANEL_API_TIMEOUT_MS } from '@/shared/api/panel-api';
import { createPartnerApi } from '@/shared/api/partner-api';

/** O cadastro de parceiros de verdade, pelo BFF; a tela recebe outro em teste. */
export const defaultPartnerApi = createPartnerApi(
  createHttpClient({
    baseUrl: PANEL_API_ROUTE,
    timeoutMs: PANEL_API_TIMEOUT_MS,
  }),
);
