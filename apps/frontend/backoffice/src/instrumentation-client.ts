import { installHistoryPosition } from './core/session/history-position';

// WHY: roda antes de o roteador escrever no histórico, para a entrada de uma página recarregada não perder a posição.
installHistoryPosition();
