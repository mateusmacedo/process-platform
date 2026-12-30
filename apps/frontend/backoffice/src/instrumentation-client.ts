import { installHistoryPosition } from './core/session/history-position';
import { markNavigationStart } from './shared/hooks/use-screen-ready';

// WHY: roda antes de o roteador escrever no histórico, para a entrada de uma página recarregada não perder a posição.
installHistoryPosition();

// WHY: só a troca de rota abre uma tela nova; mudar o endereço na mesma rota não pode virar o começo da próxima medida.
export function onRouterTransitionStart(url: string): void {
  if (
    new URL(url, window.location.href).pathname !== window.location.pathname
  ) {
    markNavigationStart();
  }
}
