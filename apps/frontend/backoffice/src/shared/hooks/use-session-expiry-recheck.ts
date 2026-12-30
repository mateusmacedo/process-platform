import { useEffect } from 'react';

import { onSessionExpired } from '@/shared/api/access-failures';

import { shouldRereadSession } from './session-reread';

const EXPIRY_REREAD_STORAGE_KEY = 'bo_unauthorized_session_reread';

/**
 * Relê a sessão quando um pedido volta `401`; sem sessão, a releitura leva ao `/entrar`.
 *
 * WHY: com a sessão ainda válida no BFF, a tela releria e receberia o mesmo `401` sem parar; uma releitura por minuto
 * corta o ciclo.
 */
export function useSessionExpiryRecheck(recheck: () => void): void {
  useEffect(
    () =>
      onSessionExpired(() => {
        if (shouldRereadSession(EXPIRY_REREAD_STORAGE_KEY)) {
          recheck();
        }
      }),
    [recheck],
  );
}
