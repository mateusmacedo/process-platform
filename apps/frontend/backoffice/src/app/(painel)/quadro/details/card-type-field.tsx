import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { BoardCommands } from '../board-commands';
import type { BoardCard, BoardCardType } from '../model/board';
import { DEFAULT_CARD_TYPE_NAME } from '../model/card-types';

export interface CardTypeFieldProps {
  readonly card: BoardCard;
  /** Tipos do catálogo do quadro. */
  readonly types: readonly BoardCardType[];
  readonly commands: Pick<BoardCommands, 'setCardType'>;
}

/** Tipo do card, escolhido entre os do quadro; o tipo padrão vale para o card que não tem outro. */
export function CardTypeField({
  card,
  types,
  commands,
}: Readonly<CardTypeFieldProps>) {
  const id = useId();
  const known = types.some((type) => type.id === card.typeId);
  const help =
    types.length === 0
      ? 'Crie os tipos do quadro em "Tipos", na barra do quadro.'
      : undefined;

  return (
    <CFormSelect
      id={id}
      label="Tipo"
      value={known ? card.typeId : ''}
      text={help}
      onChange={(event) =>
        commands.setCardType({
          cardId: card.id,
          typeId: event.target.value || undefined,
        })
      }
    >
      <option value="">{DEFAULT_CARD_TYPE_NAME}</option>
      {types.map((type) => (
        <option key={type.id} value={type.id}>
          {type.name}
        </option>
      ))}
    </CFormSelect>
  );
}
