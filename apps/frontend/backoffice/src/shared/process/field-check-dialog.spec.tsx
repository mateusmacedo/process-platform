import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { type ApiFailure, failed, succeeded } from '@/shared/api/api-result';
import type { FieldCheckVerdict } from '@/shared/api/field-check-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import { TaskDecisionDialog } from './task-decision-dialog';

const CHECK = {
  connectionId: 'conn-1',
  path: '/cnpj/v1/{valor}',
  message: 'CNPJ não encontrado.',
  whenUnavailable: 'allow',
} as const;

function taskWith(whenUnavailable: 'allow' | 'block' = 'allow'): TaskData {
  return fakeTask({
    stepName: 'Cadastrar',
    fields: [
      {
        id: 'f-1',
        label: 'CNPJ',
        type: 'text',
        required: true,
        check: { ...CHECK, whenUnavailable },
      },
    ],
  });
}

const REFUSED: FieldCheckVerdict = {
  result: 'refused',
  message: 'CNPJ não encontrado.',
};

const UNAVAILABLE: FieldCheckVerdict = {
  result: 'unavailable',
  message: null,
};

function refusal(code: string, status: number): ApiFailure {
  return failed({
    kind: 'invalid',
    status,
    problem: {
      type: code,
      title: 'CNPJ não encontrado.',
      status,
      fields: [{ name: 'f-1', message: '' }],
    },
  });
}

async function renderDialog(tasks: FakeTaskApi, task: TaskData) {
  const onDecided = vi.fn();
  render(
    <PanelApiProvider value={{ tasks } as unknown as PanelApi}>
      <TaskDecisionDialog
        task={task}
        workspaceId="w-1"
        onClose={vi.fn()}
        onDecided={onDecided}
      />
    </PanelApiProvider>,
  );
  const dialog = await screen.findByRole('dialog', {
    name: 'Decidir: Cadastrar',
  });
  await waitFor(() => expect(within(dialog).getByLabelText('CNPJ')));
  return { dialog, onDecided };
}

async function open(whenUnavailable: 'allow' | 'block' = 'allow') {
  const task = taskWith(whenUnavailable);
  const tasks = fakeTaskApi([task]);
  const opened = await renderDialog(tasks, task);
  return { ...opened, tasks };
}

function type(dialog: HTMLElement, value: string): HTMLElement {
  const input = within(dialog).getByLabelText('CNPJ');
  fireEvent.change(input, { target: { value } });
  return input;
}

function leave(dialog: HTMLElement, value: string): HTMLElement {
  const input = type(dialog, value);
  fireEvent.blur(input);
  return input;
}

function complete(dialog: HTMLElement): void {
  fireEvent.click(
    within(dialog).getByRole('button', { name: 'Concluir etapa' }),
  );
}

describe('TaskDecisionDialog com campo conferido por API', () => {
  it('confere ao sair do campo, uma vez por valor, e anuncia o aceite', async () => {
    const { dialog, tasks } = await open();

    const input = leave(dialog, '123');

    expect(within(dialog).getByText('Conferindo na API…')).toBeTruthy();
    expect(await within(dialog).findByText('Aceito pela API.')).toBeTruthy();
    fireEvent.blur(input);
    expect(tasks.checks).toEqual([
      {
        workspaceId: 'w-1',
        taskId: 'run-1.a-1',
        fieldId: 'f-1',
        value: '123',
        idempotencyKey: expect.any(String),
      },
    ]);
  });

  it('não confere o campo vazio', async () => {
    const { dialog, tasks } = await open();

    leave(dialog, '   ');

    expect(tasks.checks).toEqual([]);
  });

  it('marca o campo recusado com a mensagem do desenho', async () => {
    const { dialog, tasks } = await open();
    tasks.setVerdict(REFUSED);

    const input = leave(dialog, '123');

    expect(await within(dialog).findByText(REFUSED.message ?? '')).toBeTruthy();
    expect(input.getAttribute('aria-invalid')).toBe('true');
    const described = input.getAttribute('aria-describedby') as string;
    expect(document.getElementById(described)?.textContent).toBe(
      REFUSED.message,
    );
  });

  it.each([
    ['allow', /fica registrado como não conferido/],
    ['block', /a etapa não conclui sem essa conferência/],
  ] as const)(
    'sem resposta da API, avisa o que acontece com %s e confere de novo a pedido',
    async (whenUnavailable, text) => {
      const { dialog, tasks } = await open(whenUnavailable);
      tasks.setVerdict(UNAVAILABLE);

      leave(dialog, '123');
      expect(await within(dialog).findByText(text)).toBeTruthy();
      tasks.setVerdict({ result: 'accepted', message: null });
      fireEvent.click(
        within(dialog).getByRole('button', {
          name: 'Conferir de novo o campo CNPJ',
        }),
      );

      expect(await within(dialog).findByText('Aceito pela API.')).toBeTruthy();
      expect(tasks.checks).toHaveLength(2);
    },
  );

  it('no limite de conferências, diz para esperar e deixa tentar de novo', async () => {
    const { dialog, tasks } = await open();
    tasks.failNext('checkField', refusal('too_many_checks', 429));

    leave(dialog, '123');

    expect(
      await within(dialog).findByText(/Muitas conferências seguidas/),
    ).toBeTruthy();
    expect(
      within(dialog).getByRole('button', {
        name: 'Conferir de novo o campo CNPJ',
      }),
    ).toBeTruthy();
  });

  it('descarta a resposta atrasada de um valor antigo', async () => {
    const task = taskWith();
    const answers: Array<(verdict: FieldCheckVerdict) => void> = [];
    const tasks: FakeTaskApi = {
      ...fakeTaskApi([task]),
      checkField: () =>
        new Promise((resolve) => {
          answers.push((verdict) => resolve(succeeded(verdict)));
        }),
    };
    const { dialog } = await renderDialog(tasks, task);

    leave(dialog, '1');
    leave(dialog, '2');
    answers[1]({ result: 'accepted', message: null });
    expect(await within(dialog).findByText('Aceito pela API.')).toBeTruthy();
    answers[0](REFUSED);
    type(dialog, '1');

    expect(within(dialog).queryByText(REFUSED.message ?? '')).toBeNull();
    type(dialog, '2');
    expect(within(dialog).getByText('Aceito pela API.')).toBeTruthy();
  });

  it('na recusa da conclusão, mostra a mensagem no campo e leva o foco a ele', async () => {
    const { dialog, tasks, onDecided } = await open();
    tasks.failNext('decideTask', refusal('field_check_refused', 422));
    const input = type(dialog, '123');

    complete(dialog);

    await waitFor(() => expect(document.activeElement).toBe(input));
    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(within(dialog).getByText('CNPJ não encontrado.')).toBeTruthy();
    expect(onDecided).not.toHaveBeenCalled();
  });

  it('com dois campos conferidos, a recusa vai para o campo que o serviço apontou', async () => {
    const first = taskWith().fields[0];
    const task = fakeTask({
      stepName: 'Cadastrar',
      fields: [first, { ...first, id: 'f-2', label: 'Inscrição' }],
    });
    const tasks = fakeTaskApi([task]);
    const { dialog } = await renderDialog(tasks, task);
    tasks.failNext(
      'decideTask',
      failed({
        kind: 'invalid',
        status: 422,
        problem: {
          type: 'field_check_refused',
          title: 'Inscrição não encontrada.',
          status: 422,
          fields: [{ name: 'f-2', message: '' }],
        },
      }),
    );
    type(dialog, '123');
    const second = within(dialog).getByLabelText('Inscrição');
    fireEvent.change(second, { target: { value: '9' } });

    complete(dialog);

    await waitFor(() => expect(document.activeElement).toBe(second));
    expect(
      within(dialog).getByLabelText('CNPJ').getAttribute('aria-invalid'),
    ).toBeNull();
  });

  it('em outra falha da conferência, mostra o motivo e deixa tentar de novo', async () => {
    const { dialog, tasks } = await open();
    tasks.failNext('checkField', failed({ kind: 'network' }));

    leave(dialog, '123');

    expect(
      await within(dialog).findByText(/Não foi possível falar/),
    ).toBeTruthy();
    expect(
      within(dialog).getByRole('button', {
        name: 'Conferir de novo o campo CNPJ',
      }),
    ).toBeTruthy();
  });

  it('não confere o valor acima de 200 caracteres', async () => {
    const { dialog, tasks } = await open();

    leave(dialog, 'a'.repeat(201));

    expect(tasks.checks).toEqual([]);
  });

  it('no limite da conclusão, avisa e mantém o que foi preenchido', async () => {
    const { dialog, tasks } = await open();
    tasks.failNext('decideTask', refusal('too_many_checks', 429));
    const input = type(dialog, '123') as HTMLInputElement;

    complete(dialog);

    expect(
      await within(dialog).findByText(/Muitas conferências seguidas/),
    ).toBeTruthy();
    expect(input.value).toBe('123');
  });

  it('sem resposta na conclusão, mantém o que foi preenchido', async () => {
    const { dialog, tasks } = await open('block');
    tasks.failNext('decideTask', refusal('field_check_unavailable', 409));
    const input = type(dialog, '123') as HTMLInputElement;

    complete(dialog);

    expect(await within(dialog).findByText(/a etapa não conclui/)).toBeTruthy();
    expect(input.value).toBe('123');
  });

  it('durante o envio, o botão diz que está conferindo', async () => {
    const task = taskWith();
    const tasks: FakeTaskApi = {
      ...fakeTaskApi([task]),
      decideTask: () => new Promise(() => undefined),
    };
    const { dialog } = await renderDialog(tasks, task);
    type(dialog, '123');

    complete(dialog);

    expect(
      await within(dialog).findByRole('button', {
        name: /Conferindo na API…/,
      }),
    ).toBeTruthy();
  });
});
