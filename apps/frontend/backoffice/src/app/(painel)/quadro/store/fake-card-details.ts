import { succeeded } from '@/shared/api/api-result';
import type { CardDetailsApi } from '@/shared/api/card-details-api';
import { missingFields, withFieldChanges } from './fake-board-changes';
import {
  type FakeCard,
  type FakeChecklistItem,
  NOT_FOUND,
  refusal,
} from './fake-board-records';
import { cardOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';
import { blankCard, changedCard, withCardInColumn } from './fake-card-core';

type ChecklistApi = Pick<
  CardDetailsApi,
  | 'addChecklistItem'
  | 'checkChecklistItem'
  | 'removeChecklistItem'
  | 'convertChecklistItem'
>;

interface ChecklistEntryParams {
  readonly card: FakeCard;
  readonly itemId: string;
}

function checklistEntry({
  card,
  itemId,
}: ChecklistEntryParams): FakeChecklistItem | undefined {
  return card.checklist.find((entry) => entry.id === itemId);
}

function checklistWithout({
  card,
  itemId,
}: ChecklistEntryParams): FakeChecklistItem[] {
  return card.checklist.filter((entry) => entry.id !== itemId);
}

function chooseCardTypeRoute(
  world: FakeWorld,
): CardDetailsApi['chooseCardType'] {
  return (choice) =>
    world.handle({
      call: { method: 'chooseCardType', ...choice },
      run: () =>
        world.onCard({
          cardId: choice.cardId,
          run: ({ board, card }) => {
            if (choice.typeId === null) {
              return changedCard({
                world,
                cardId: card.id,
                change: (current) => ({ ...current, typeId: null, fields: {} }),
              });
            }
            const type = board.cardTypes.find(
              (one) => one.id === choice.typeId,
            );
            if (!type) {
              return refusal(NOT_FOUND);
            }
            const fields = withFieldChanges({
              current: {},
              changes: choice.fields ?? {},
            });
            const missing = missingFields({ type, values: fields });
            if (missing.length > 0) {
              return refusal({
                status: 422,
                code: 'invalid_card_fields',
                fields: missing,
              });
            }
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => ({ ...current, typeId: type.id, fields }),
            });
          },
        }),
    });
}

function chooseCardLabelRoute(
  world: FakeWorld,
): CardDetailsApi['chooseCardLabel'] {
  return (choice) =>
    world.handle({
      call: { method: 'chooseCardLabel', ...choice },
      run: () =>
        world.onCard({
          cardId: choice.cardId,
          run: ({ board, card }) => {
            if (!board.labels.some((label) => label.id === choice.labelId)) {
              return refusal(NOT_FOUND);
            }
            const others = card.labelIds.filter((id) => id !== choice.labelId);
            const labelIds = choice.on ? [...others, choice.labelId] : others;
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => ({ ...current, labelIds }),
            });
          },
        }),
    });
}

function chooseAssigneeRoute(
  world: FakeWorld,
): CardDetailsApi['chooseAssignee'] {
  return (choice) =>
    world.handle({
      call: { method: 'chooseAssignee', ...choice },
      run: () =>
        world.onCard({
          cardId: choice.cardId,
          run: ({ card }) => {
            const member = world
              .members()
              .some((person) => person.personId === choice.personId);
            if (choice.personId !== null && !member) {
              return refusal({ status: 400, code: 'invalid_input' });
            }
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => ({
                ...current,
                assigneeId: choice.personId,
              }),
            });
          },
        }),
    });
}

function checkChecklistItemRoute(
  world: FakeWorld,
): CardDetailsApi['checkChecklistItem'] {
  return (check) =>
    world.handle({
      call: { method: 'checkChecklistItem', ...check },
      run: () =>
        world.onCard({
          cardId: check.cardId,
          run: ({ card }) => {
            if (!checklistEntry({ card, itemId: check.itemId })) {
              return refusal(NOT_FOUND);
            }
            const checklist = card.checklist.map((entry) =>
              entry.id === check.itemId
                ? { ...entry, done: check.done }
                : entry,
            );
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => ({ ...current, checklist }),
            });
          },
        }),
    });
}

function removeChecklistItemRoute(
  world: FakeWorld,
): CardDetailsApi['removeChecklistItem'] {
  return (removal) =>
    world.handle({
      call: { method: 'removeChecklistItem', ...removal },
      run: () =>
        world.onCard({
          cardId: removal.cardId,
          run: ({ card }) => {
            if (!checklistEntry({ card, itemId: removal.itemId })) {
              return refusal(NOT_FOUND);
            }
            const checklist = checklistWithout({
              card,
              itemId: removal.itemId,
            });
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => ({ ...current, checklist }),
            });
          },
        }),
    });
}

function convertChecklistItemRoute(
  world: FakeWorld,
): CardDetailsApi['convertChecklistItem'] {
  return (conversion) =>
    world.handle({
      call: { method: 'convertChecklistItem', ...conversion },
      run: () =>
        world.onCard({
          cardId: conversion.cardId,
          run: ({ column, card }) => {
            const entry = checklistEntry({ card, itemId: conversion.itemId });
            if (!entry) {
              return refusal(NOT_FOUND);
            }
            const child = blankCard({
              world,
              draft: {
                columnId: column.id,
                title: entry.text,
                parentId: card.id,
              },
            });
            world.changeColumn({
              columnId: column.id,
              change: (current) =>
                withCardInColumn({ column: current, card: child }),
            });
            const parent = world.changeCard({
              cardId: card.id,
              change: (current) => ({
                ...current,
                checklist: checklistWithout({
                  card: current,
                  itemId: entry.id,
                }),
                revision: current.revision + 1,
              }),
            });
            if (!parent) {
              return refusal(NOT_FOUND);
            }
            return succeeded(cardOf({ board: parent.board, card: child }));
          },
        }),
    });
}

function createFakeChecklist(world: FakeWorld): ChecklistApi {
  return {
    addChecklistItem: (addition) =>
      world.handle({
        call: { method: 'addChecklistItem', ...addition },
        run: () =>
          world.onCard({
            cardId: addition.cardId,
            run: ({ card }) => {
              const entry: FakeChecklistItem = {
                id: world.nextId('i'),
                text: addition.text,
                done: false,
              };
              return changedCard({
                world,
                cardId: card.id,
                change: (current) => ({
                  ...current,
                  checklist: [...current.checklist, entry],
                }),
              });
            },
          }),
      }),
    checkChecklistItem: checkChecklistItemRoute(world),
    removeChecklistItem: removeChecklistItemRoute(world),
    convertChecklistItem: convertChecklistItemRoute(world),
  };
}

/** O tipo, as etiquetas, o prazo, o responsável e o checklist do card. */
export function createFakeCardDetails(world: FakeWorld): CardDetailsApi {
  return {
    chooseCardType: chooseCardTypeRoute(world),
    chooseCardLabel: chooseCardLabelRoute(world),
    chooseDue: (choice) =>
      world.handle({
        call: { method: 'chooseDue', ...choice },
        run: () =>
          changedCard({
            world,
            cardId: choice.cardId,
            change: (card) => ({
              ...card,
              dueDate: choice.date,
              dueDone: choice.date === null ? false : card.dueDone,
            }),
          }),
      }),
    completeDue: (completion) =>
      world.handle({
        call: { method: 'completeDue', ...completion },
        run: () =>
          changedCard({
            world,
            cardId: completion.cardId,
            change: (card) => ({ ...card, dueDone: completion.done }),
          }),
      }),
    chooseAssignee: chooseAssigneeRoute(world),
    ...createFakeChecklist(world),
  };
}
