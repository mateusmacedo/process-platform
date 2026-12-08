import type { BoardRuleName } from '@/shared/api/board-contract';
import type { ProblemField } from '@/shared/api/problem';
import type { ProcessRun } from '@/shared/process/run';

import type {
  BoardProcess,
  BoardStartBinding,
  CardStepLink,
  LabelColor,
} from '../model/board';
import type {
  CardFieldDefinition,
  CardFieldValue,
} from '../model/card-field-types';

/** Valores dos campos do tipo do card pelo nome; `null` tira o valor do campo. */
export type FieldChanges = Readonly<Record<string, CardFieldValue | null>>;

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
      readonly fields?: FieldChanges;
    }
  | {
      readonly kind: 'move-card';
      readonly cardId: string;
      readonly columnId: string;
      /** Card da coluna de destino que fica logo depois; sem ele, o fim da coluna. */
      readonly beforeCardId?: string;
    }
  | CardDetailIntent
  | CardTreeIntent
  | CardExtraIntent
  | CatalogIntent;

/** O conteúdo do card que muda por comando próprio: tipo, etiquetas, prazo, responsável e checklist. */
export type CardDetailIntent =
  | {
      readonly kind: 'set-card-type';
      readonly cardId: string;
      /** `null` volta o card ao tipo padrão, sem valores. */
      readonly typeId: string | null;
      readonly fields?: FieldChanges;
    }
  | {
      readonly kind: 'card-label';
      readonly cardId: string;
      readonly labelId: string;
      readonly on: boolean;
    }
  | {
      readonly kind: 'due';
      readonly cardId: string;
      /** `AAAA-MM-DD`; `null` tira o prazo. */
      readonly date: string | null;
    }
  | {
      readonly kind: 'due-done';
      readonly cardId: string;
      readonly done: boolean;
    }
  | {
      readonly kind: 'assignee';
      readonly cardId: string;
      /** Id interno da pessoa do espaço; `null` tira o responsável. */
      readonly personId: string | null;
    }
  | {
      readonly kind: 'add-checklist-item';
      readonly cardId: string;
      readonly text: string;
    }
  | {
      readonly kind: 'check-item';
      readonly cardId: string;
      readonly itemId: string;
      readonly done: boolean;
    }
  | {
      readonly kind: 'remove-checklist-item';
      readonly cardId: string;
      readonly itemId: string;
    }
  | {
      /** O item vira card filho, no fim da coluna do pai; `createdId` é o filho. */
      readonly kind: 'convert-checklist-item';
      readonly cardId: string;
      readonly itemId: string;
    };

/** A posição do card entre os outros: pai, bloqueios, arquivo, cópia e relações. */
export type CardTreeIntent =
  | {
      readonly kind: 'parent';
      readonly cardId: string;
      /** `null` solta o card do pai. */
      readonly parentId: string | null;
    }
  | {
      readonly kind: 'blocker';
      readonly cardId: string;
      readonly blockerId: string;
      readonly on: boolean;
    }
  | { readonly kind: 'archive-card'; readonly cardId: string }
  | { readonly kind: 'restore-card'; readonly cardId: string }
  /** Copia o card com os descendentes; `createdId` é a cópia do card escolhido. */
  | { readonly kind: 'copy-card'; readonly cardId: string }
  | {
      readonly kind: 'relation';
      readonly cardId: string;
      /** Card de outro quadro do mesmo espaço. */
      readonly relatedCardId: string;
      readonly on: boolean;
    };

/** O que o card tem fora do item dele e os campos de transição que o motor de processos do navegador grava. */
export type CardExtraIntent =
  | {
      readonly kind: 'add-comment';
      readonly cardId: string;
      readonly text: string;
    }
  | {
      readonly kind: 'remove-comment';
      readonly cardId: string;
      readonly commentId: string;
    }
  | {
      readonly kind: 'add-attachment';
      readonly cardId: string;
      readonly name: string;
      /** `data:` URL em base64 de um arquivo, como o `FileReader` lê, ou o endereço `http` ou `https` de um link. */
      readonly url: string;
    }
  | {
      readonly kind: 'remove-attachment';
      readonly cardId: string;
      readonly attachmentId: string;
    }
  | {
      readonly kind: 'card-process';
      readonly cardId: string;
      /** `null` tira a execução do card. */
      readonly process: ProcessRun | null;
    }
  | {
      readonly kind: 'card-step-of';
      readonly cardId: string;
      /** `null` desfaz a ligação com a etapa do outro card. */
      readonly stepOf: CardStepLink | null;
    };

/** Os catálogos do quadro (tipos de card e etiquetas) e os vínculos de processo dele. */
export type CatalogIntent =
  | {
      readonly kind: 'add-card-type';
      readonly name: string;
      readonly color: LabelColor;
      readonly fields?: readonly CardFieldDefinition[];
    }
  | {
      readonly kind: 'edit-card-type';
      readonly typeId: string;
      readonly name?: string;
      readonly color?: LabelColor;
    }
  | {
      readonly kind: 'card-type-fields';
      readonly typeId: string;
      readonly fields: readonly CardFieldDefinition[];
    }
  | { readonly kind: 'remove-card-type'; readonly typeId: string }
  | {
      readonly kind: 'add-label';
      readonly name: string;
      readonly color: LabelColor;
    }
  | {
      readonly kind: 'edit-label';
      readonly labelId: string;
      readonly name?: string;
      readonly color?: LabelColor;
    }
  | { readonly kind: 'remove-label'; readonly labelId: string }
  | {
      /** Os inícios automáticos e os roteiros do quadro; os dois vazios tiram o campo do serviço. */
      readonly kind: 'legacy-bindings';
      readonly startBindings: readonly BoardStartBinding[];
      readonly processes: readonly BoardProcess[];
    };

/**
 * Como a intenção terminou: aceita (com o id do que ela criou) ou recusada, com o motivo para a tela e, quando o
 * serviço disser, os campos recusados, para o formulário marcar cada um.
 */
export type IntentOutcome =
  | { readonly kind: 'done'; readonly createdId?: string }
  | {
      readonly kind: 'refused';
      readonly message: string;
      readonly fields?: readonly ProblemField[];
    };
