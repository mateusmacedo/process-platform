import type { SaveStatus } from './store/board-store';
import type { LoadPhase } from './store/load-phase';

/** A saída da gravação que parou por falha passageira: mandar de novo o mesmo comando. */
export interface SaveActions {
  readonly retry: () => void;
}

/** O que a tela sabe da leitura do quadro no serviço e do envio dos comandos. */
export interface BoardStorage {
  /** O quadro já foi lido. */
  readonly loaded: boolean;
  /** O que a tela mostra no lugar do quadro: o carregamento, a falha da leitura ou o quadro. */
  readonly phase: LoadPhase;
  readonly retryLoad: () => void;
  readonly save: SaveStatus;
  readonly saveActions?: SaveActions;
  /**
   * Envia já o que espera e devolve a situação dos comandos quando não há mais envio pendente: é o que espera quem vai
   * abrir uma página que lê o quadro do serviço.
   */
  readonly flush?: () => Promise<SaveStatus>;
}
