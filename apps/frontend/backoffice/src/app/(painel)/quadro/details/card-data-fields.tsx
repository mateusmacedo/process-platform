import type { BoardCommands } from '../board-commands';
import type { Board, BoardCard } from '../model/board';
import { cardTypesOf } from '../model/card-types';
import { AssigneeField } from './assignee-field';
import { CardFieldsSection } from './card-fields-section';
import { CardTypeField } from './card-type-field';
import { DueField } from './due-field';
import { LabelsField } from './labels-field';
import { useBoardPeople } from './use-card-readings';

export interface CardDataFieldsProps {
  readonly card: BoardCard;
  readonly board: Board;
  readonly commands: BoardCommands;
}

/** Os dados do card: o tipo e os campos dele, as etiquetas, o responsável e o prazo. */
export function CardDataFields({
  card,
  board,
  commands,
}: Readonly<CardDataFieldsProps>) {
  const types = cardTypesOf(board);
  const type = types.find((candidate) => candidate.id === card.typeId);
  const people = useBoardPeople(board);
  return (
    <>
      <CardTypeField card={card} types={types} commands={commands} />
      <CardFieldsSection
        key={card.id}
        card={card}
        type={type}
        commands={commands}
      />
      <LabelsField card={card} labels={board.labels} commands={commands} />
      <AssigneeField card={card} people={people} commands={commands} />
      <DueField card={card} commands={commands} />
    </>
  );
}
