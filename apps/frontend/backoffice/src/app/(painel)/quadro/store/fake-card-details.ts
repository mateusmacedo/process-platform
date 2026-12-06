import { succeeded } from '@/shared/api/api-result';
import type { CardDetailsApi } from '@/shared/api/card-details-api';
import {
  cardOf,
  type FakeChecklistItem,
  type FoundCard,
  missingFields,
  refusal,
  withFieldChanges,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';
import { blankCard, changedCard } from './fake-card-core';

/** O tipo, as etiquetas, o prazo, o responsável e o checklist do card. */
export function createFakeCardDetails(world: FakeWorld): CardDetailsApi {
  const { handle, onCard } = world;

  function item(found: FoundCard, itemId: string) {
    return found.card.checklist.find((entry) => entry.id === itemId);
  }

  return {
    chooseCardType: (choice) =>
      handle({ method: 'chooseCardType', ...choice }, () =>
        onCard(choice.cardId, (found) => {
          const { board, card } = found;
          if (choice.typeId === null) {
            card.typeId = null;
            card.fields = {};
            return changedCard(found);
          }
          const type = board.cardTypes.find((one) => one.id === choice.typeId);
          if (!type) {
            return refusal(404, 'not_found');
          }
          const fields = withFieldChanges({}, choice.fields ?? {});
          const missing = missingFields(type, fields);
          if (missing.length > 0) {
            return refusal(422, 'invalid_card_fields', missing);
          }
          card.typeId = type.id;
          card.fields = fields;
          return changedCard(found);
        }),
      ),
    chooseCardLabel: (choice) =>
      handle({ method: 'chooseCardLabel', ...choice }, () =>
        onCard(choice.cardId, (found) => {
          const { board, card } = found;
          if (!board.labels.some((label) => label.id === choice.labelId)) {
            return refusal(404, 'not_found');
          }
          const others = card.labelIds.filter((id) => id !== choice.labelId);
          card.labelIds = choice.on ? [...others, choice.labelId] : others;
          return changedCard(found);
        }),
      ),
    chooseDue: (choice) =>
      handle({ method: 'chooseDue', ...choice }, () =>
        onCard(choice.cardId, (found) => {
          found.card.dueDate = choice.date;
          if (choice.date === null) {
            found.card.dueDone = false;
          }
          return changedCard(found);
        }),
      ),
    completeDue: (completion) =>
      handle({ method: 'completeDue', ...completion }, () =>
        onCard(completion.cardId, (found) => {
          found.card.dueDone = completion.done;
          return changedCard(found);
        }),
      ),
    chooseAssignee: (choice) =>
      handle({ method: 'chooseAssignee', ...choice }, () =>
        onCard(choice.cardId, (found) => {
          const member = world.members.some(
            (person) => person.personId === choice.personId,
          );
          if (choice.personId !== null && !member) {
            return refusal(400, 'invalid_input');
          }
          found.card.assigneeId = choice.personId;
          return changedCard(found);
        }),
      ),
    addChecklistItem: (addition) =>
      handle({ method: 'addChecklistItem', ...addition }, () =>
        onCard(addition.cardId, (found) => {
          const entry: FakeChecklistItem = {
            id: world.nextId('i'),
            text: addition.text,
            done: false,
          };
          found.card.checklist.push(entry);
          return changedCard(found);
        }),
      ),
    checkChecklistItem: (check) =>
      handle({ method: 'checkChecklistItem', ...check }, () =>
        onCard(check.cardId, (found) => {
          const entry = item(found, check.itemId);
          if (!entry) {
            return refusal(404, 'not_found');
          }
          entry.done = check.done;
          return changedCard(found);
        }),
      ),
    removeChecklistItem: (removal) =>
      handle({ method: 'removeChecklistItem', ...removal }, () =>
        onCard(removal.cardId, (found) => {
          if (!item(found, removal.itemId)) {
            return refusal(404, 'not_found');
          }
          found.card.checklist = found.card.checklist.filter(
            (entry) => entry.id !== removal.itemId,
          );
          return changedCard(found);
        }),
      ),
    convertChecklistItem: (conversion) =>
      handle({ method: 'convertChecklistItem', ...conversion }, () =>
        onCard(conversion.cardId, (found) => {
          const entry = item(found, conversion.itemId);
          if (!entry) {
            return refusal(404, 'not_found');
          }
          const child = blankCard(world, {
            columnId: found.column.id,
            title: entry.text,
            parentId: found.card.id,
          });
          found.column.cards.push(child);
          found.card.checklist = found.card.checklist.filter(
            (other) => other !== entry,
          );
          found.card.revision += 1;
          return succeeded(cardOf(found.board, child));
        }),
      ),
  };
}
