import { createAccessApi } from '@/shared/api/access-api';

/** A administração de acesso de verdade, pelo BFF; as telas recebem outra em teste. */
export const defaultAccessApi = createAccessApi();
