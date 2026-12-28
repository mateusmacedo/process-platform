import { readAppConfig } from '@/core/config/app-config';
import { structureConsole } from '@/core/log/next-console';
import { logRequests } from '@/core/log/request-log';
import { writeServerLog } from '@/core/log/server-log';

/**
 * WHY: encerra o processo em vez de lançar o erro. O Next registraria a exceção, continuaria no ar e responderia 500 a
 * tudo, e o orquestrador só veria um painel doente, sem o motivo na saída.
 */
function refuseInvalidConfig(): void {
  try {
    readAppConfig(process.env);
  } catch (error) {
    writeServerLog('error', {
      message: 'O painel não subiu: configuração inválida',
      reason: error instanceof Error ? error.message : String(error),
    });
    process.exit(1);
  }
}

/** Prepara o servidor antes de ele aceitar pedidos: o log e a conferência da configuração. */
export function prepareServer(): void {
  if (process.env.NODE_ENV === 'production') {
    structureConsole(console);
    logRequests();
  }
  refuseInvalidConfig();
}
