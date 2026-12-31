import { fireEvent, render, screen, within } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { failed, kindOfStatus, succeeded } from '@/shared/api/api-result';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import type { CardData } from '@/shared/api/board-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';

import { testSession } from './process-providers-test-kit';
import { TaskDecisionDialog } from './task-decision-dialog';

const TASK = fakeTask({
  taskId: 'run-1.a-1',
  stepName: 'Justificar compra',
  instructions: 'Explique por que a compra é necessária.',
  fields: [{ id: 'f-1', label: 'Motivo', type: 'long-text', required: false }],
});

const CARD = {
  id: 'card-1',
  boardId: 'board-1',
  title: 'Compra de notebook',
  description: 'A nova analista começa na segunda.',
  fields: {},
} as unknown as CardData;

const PERMISSIONS = ['tasks:read', 'tasks:complete', 'boards:read'];
const NOT_FOUND = 'Fonte não localizada';
const SLOW = { timeout: 3000 };

function answeringAssistance(excerpt: string) {
  const fake = createFakeAssistanceApi();
  fake.enable('w-1');
  const requestSuggestion: AssistanceApi['requestSuggestion'] = async (
    creation,
  ) => {
    const result = await fake.requestSuggestion(creation);
    if (result.ok) {
      const { id } = result.value;
      fake.addPart(id, {
        kind: 'understanding',
        understanding: 'O motivo foi encontrado.',
        sourceExcerpt: excerpt,
      });
      fake.addPart(id, {
        kind: 'explanation',
        explained: true,
        content: {
          operations: [],
          openQuestions: [],
          examples: [],
          explanation: {
            text: '',
            references: [],
            limitations: [],
            fieldSuggestion: { fieldId: 'f-1', value: 'Comprar notebook.' },
          },
        },
      });
      fake.finish(id, { status: 'ready' });
    }
    return result;
  };
  return { ...fake, requestSuggestion };
}

interface Setup {
  readonly excerpt: string;
  readonly cardFails?: boolean;
}

async function suggest({ excerpt, cardFails }: Setup): Promise<HTMLElement> {
  const viewCard = async () =>
    cardFails
      ? failed({ kind: kindOfStatus(403), status: 403 })
      : succeeded(CARD);
  const api = {
    tasks: fakeTaskApi([TASK]),
    assistance: answeringAssistance(excerpt),
    cards: { viewCard },
  } as unknown as PanelApi;
  render(
    <SessionProvider value={testSession('w-1', PERMISSIONS)}>
      <PanelApiProvider value={api}>
        <TaskDecisionDialog
          task={TASK}
          workspaceId="w-1"
          onClose={vi.fn()}
          onDecided={vi.fn()}
        />
      </PanelApiProvider>
    </SessionProvider>,
  );
  for (const name of ['Ajudar a preencher: Motivo', 'Gerar sugestão']) {
    fireEvent.click(await screen.findByRole('button', { name }, SLOW));
  }
  await screen.findByRole('button', { name: 'Inserir no formulário' }, SLOW);
  return screen.getByRole('dialog');
}

describe('rótulo da fonte do trecho usado', () => {
  it.each([
    ['por que a compra é necessária', 'Tarefa'],
    ['começa na segunda', 'Cartão: Descrição'],
    ['trecho que ninguém escreveu', NOT_FOUND],
  ])('o trecho "%s" aparece com a fonte', async (excerpt, label) => {
    const dialog = await suggest({ excerpt });

    expect(await within(dialog).findByText(label, {}, SLOW)).toBeTruthy();
    expect(dialog.textContent).toContain(excerpt);
  });

  it('com o cartão ilegível, o trecho dele fica sem fonte', async () => {
    const dialog = await suggest({
      excerpt: 'começa na segunda',
      cardFails: true,
    });

    expect(await within(dialog).findByText(NOT_FOUND, {}, SLOW)).toBeTruthy();
    expect(dialog.textContent).not.toContain('Cartão: ');
  });
});
