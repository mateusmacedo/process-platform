import type { Instrumentation } from 'next';

/**
 * Os ganchos do servidor do Next: a partida e o erro de um pedido.
 *
 * WHY: o Next compila este arquivo também para o runtime de borda, que não tem `process.stdout` nem `process.exit`. O
 * painel só roda em Node, e a condição, que ele resolve no build, deixa o código de Node fora da outra versão.
 */
export async function register(): Promise<void> {
  if (process.env.NEXT_RUNTIME === 'nodejs') {
    const { prepareServer } = await import('./instrumentation-node');
    prepareServer();
  }
}

export const onRequestError: Instrumentation.onRequestError = async (
  ...failure
) => {
  if (process.env.NEXT_RUNTIME === 'nodejs') {
    const { logRequestError } = await import('@/core/log/request-error');
    logRequestError(...failure);
  }
};
