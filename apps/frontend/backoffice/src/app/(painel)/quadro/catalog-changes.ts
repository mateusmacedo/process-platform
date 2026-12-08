import type { ProblemField } from '@/shared/api/problem';

import type { BoardCardType, BoardLabel } from './model/board';
import type { CardFieldDefinition } from './model/card-field-types';

export interface CreateLabelInput {
  readonly name: string;
  readonly color: BoardLabel['color'];
  /** Card que já recebe a etiqueta criada. */
  readonly cardId?: string;
}

export interface UpdateLabelChange {
  readonly labelId: string;
  readonly patch: Partial<Pick<BoardLabel, 'name' | 'color'>>;
}

export interface CreateCardTypeInput {
  readonly name: string;
  readonly color: BoardCardType['color'];
}

export interface UpdateCardTypeChange {
  readonly typeId: string;
  readonly patch: Partial<Pick<BoardCardType, 'name' | 'color'>>;
}

/** Todos os campos do tipo, na ordem da tela: o campo que não vier sai do tipo. */
export interface DefineCardTypeFieldsChange {
  readonly typeId: string;
  readonly fields: readonly CardFieldDefinition[];
}

/** A recusa dos campos do tipo: a frase para a tela e cada ponto recusado, pelo caminho no esquema. */
export interface CardTypeFieldsRefusal {
  readonly message: string;
  readonly fields: readonly ProblemField[];
}
