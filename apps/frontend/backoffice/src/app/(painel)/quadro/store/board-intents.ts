import type { BoardRuleName } from '@/shared/api/board-contract';

/**
 * O que a pessoa pede ao quadro que vive no serviço `board`: cada intenção vira um comando, com a chave dela repetida
 * em cada nova tentativa da mesma ação. O nome do quadro muda pela lista de quadros, e não por aqui.
 */
export type BoardIntent =
  | { readonly kind: 'add-column'; readonly name: string }
  | {
      readonly kind: 'rename-column';
      readonly columnId: string;
      readonly name: string;
    }
  | { readonly kind: 'remove-column'; readonly columnId: string }
  | {
      readonly kind: 'move-column';
      readonly columnId: string;
      /** Posição nova, a partir de zero. */
      readonly index: number;
    }
  | {
      readonly kind: 'show-column';
      readonly columnId: string;
      readonly hidden: boolean;
    }
  | {
      readonly kind: 'lock-column';
      readonly columnId: string;
      readonly locked: boolean;
    }
  | {
      readonly kind: 'wip-limit';
      readonly columnId: string;
      /** `null` tira o limite. */
      readonly limit: number | null;
      readonly strict: boolean;
    }
  | { readonly kind: 'done-column'; readonly columnId: string | null }
  | {
      readonly kind: 'rule';
      readonly rule: BoardRuleName;
      readonly enabled: boolean;
    }
  | { readonly kind: 'code-prefix'; readonly codePrefix: string }
  | {
      readonly kind: 'add-card';
      readonly columnId: string;
      readonly title: string;
      readonly parentId?: string;
    }
  | {
      readonly kind: 'edit-card';
      readonly cardId: string;
      readonly title?: string;
      /** `null` tira a descrição. */
      readonly description?: string | null;
    }
  | {
      readonly kind: 'move-card';
      readonly cardId: string;
      readonly columnId: string;
      /** Card da coluna de destino que fica logo depois; sem ele, o fim da coluna. */
      readonly beforeCardId?: string;
    };

/** Como a intenção terminou: aceita (com o id do que ela criou) ou recusada, com o motivo para a tela. */
export type IntentOutcome =
  | { readonly kind: 'done'; readonly createdId?: string }
  | { readonly kind: 'refused'; readonly message: string };
