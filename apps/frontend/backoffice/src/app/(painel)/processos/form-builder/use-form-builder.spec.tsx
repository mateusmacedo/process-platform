import { createEvent, fireEvent, screen } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import { amount, note, openBuilder, origin } from './form-builder-test-kit';

const SELECT_PREFIX = 'Selecionar o campo ';

function button(name: string): HTMLButtonElement {
  return screen.getByRole<HTMLButtonElement>('button', { name });
}

function click(name: string) {
  fireEvent.click(button(name));
}

function selectButtons(): HTMLElement[] {
  return screen.queryAllByRole('button', {
    name: new RegExp(`^${SELECT_PREFIX}`),
  });
}

function fieldNames(): string[] {
  return selectButtons().map(
    (element) =>
      element.getAttribute('aria-label')?.slice(SELECT_PREFIX.length) ?? '',
  );
}

function selectedNames(): string[] {
  return fieldNames().filter(
    (_, index) =>
      selectButtons()[index]?.getAttribute('aria-current') === 'true',
  );
}

function announcement(): string {
  return screen.getByRole('status').textContent;
}

function namesOf(fields: readonly StepField[]): string[] {
  return fields.map((field) => field.label);
}

const fields = [amount, origin, note];

describe('construtor: incluir campos', () => {
  it('inclui em sequência, cada campo depois do selecionado', async () => {
    await openBuilder({ fields: [amount, origin] });
    click('Selecionar o campo Valor aprovado');

    click('Incluir Número');
    click('Incluir Data');

    expect(fieldNames()).toEqual([
      'Valor aprovado',
      'Campo 3',
      'Campo 4',
      'Origem do pedido',
    ]);
    expect(selectedNames()).toEqual(['Campo 4']);
  });

  it('inclui no fim quando nenhum campo está selecionado e anuncia a posição', async () => {
    await openBuilder({ fields: [amount, origin] });

    click('Incluir Número');

    expect(fieldNames()).toEqual([
      'Valor aprovado',
      'Origem do pedido',
      'Campo 3',
    ]);
    expect(announcement()).toBe('Campo incluído na posição 3: Número.');
  });

  it('inclui o primeiro campo da etapa e abre as propriedades dele', async () => {
    await openBuilder({});

    click('Incluir Lista de opções');

    expect(
      screen.getByLabelText<HTMLInputElement>('Nome do campo 1').value,
    ).toBe('Campo 1');
    expect(screen.getByLabelText('Opções do campo Campo 1')).toBeTruthy();
  });
});

describe('construtor: selecionar e editar', () => {
  it('pede a escolha de um campo enquanto nenhum está selecionado', async () => {
    await openBuilder({ fields });

    expect(
      screen.getByText(
        'Selecione um campo do formulário para ver as propriedades dele.',
      ),
    ).toBeTruthy();
    expect(selectedNames()).toEqual([]);
  });

  it('grava no rascunho o que se muda nas propriedades', async () => {
    await openBuilder({ fields });
    click('Selecionar o campo Valor aprovado');

    fireEvent.change(screen.getByLabelText('Nome do campo 1'), {
      target: { value: 'Valor final' },
    });

    expect(fieldNames()).toEqual([
      'Valor final',
      'Origem do pedido',
      'Observação',
    ]);
  });
});

describe('construtor: a chave de quem muda de nome', () => {
  const total: StepField = { ...amount, id: 'total', label: 'Valor!' };

  function rename(value: string) {
    const name = screen.getByLabelText('Nome do campo 1');
    fireEvent.change(name, { target: { value } });
  }

  function keyOf(name: string): HTMLInputElement {
    return screen.getByLabelText<HTMLInputElement>(
      `Chave nas expressões do campo ${name}`,
    );
  }

  it('não toma a chave do campo de baixo, que já tinha o nome parecido', async () => {
    await openBuilder({ fields: [note, total] });
    click('Selecionar o campo Observação');
    fireEvent.focus(screen.getByLabelText('Nome do campo 1'));

    rename('Valor');
    const renamedKey = keyOf('Valor').value;
    click('Selecionar o campo Valor!');

    expect(renamedKey).toBe('valor_2');
    expect(keyOf('Valor!').placeholder).toBe('valor');
  });

  it('não guarda a chave de um nome que era só passagem', async () => {
    await openBuilder({ fields: [note, total] });
    click('Selecionar o campo Observação');
    fireEvent.focus(screen.getByLabelText('Nome do campo 1'));

    rename('Valor');
    rename('Valor total');

    expect(keyOf('Valor total').value).toBe('');
    expect(keyOf('Valor total').placeholder).toBe('valor_total');
  });
});

describe('construtor: mover campos', () => {
  it.each([
    {
      action: 'Subir o campo Observação',
      order: ['Valor aprovado', 'Observação', 'Origem do pedido'],
      spoken: 'Observação foi para a posição 2 de 3.',
    },
    {
      action: 'Descer o campo Valor aprovado',
      order: ['Origem do pedido', 'Valor aprovado', 'Observação'],
      spoken: 'Valor aprovado foi para a posição 2 de 3.',
    },
  ])(
    'com "$action", muda a ordem, anuncia a posição e mantém o foco no botão',
    async ({ action, order, spoken }) => {
      await openBuilder({ fields });

      click(action);

      expect(fieldNames()).toEqual(order);
      expect(announcement()).toBe(spoken);
      expect(document.activeElement).toBe(button(action));
    },
  );

  it.each([
    {
      action: 'Subir o campo Origem do pedido',
      opposite: 'Descer o campo Origem do pedido',
    },
    {
      action: 'Descer o campo Origem do pedido',
      opposite: 'Subir o campo Origem do pedido',
    },
  ])(
    'leva o foco para o botão oposto quando "$action" põe o campo na ponta',
    async ({ action, opposite }) => {
      await openBuilder({ fields });

      click(action);

      expect(button(action).disabled).toBe(true);
      expect(document.activeElement).toBe(button(opposite));
    },
  );

  it('seleciona o campo movido', async () => {
    await openBuilder({ fields });

    click('Subir o campo Observação');

    expect(selectedNames()).toEqual(['Observação']);
  });
});

describe('construtor: remover campos', () => {
  it.each([
    {
      removed: 'Valor aprovado',
      neighbor: 'Origem do pedido',
      side: 'seguinte',
    },
    { removed: 'Observação', neighbor: 'Origem do pedido', side: 'anterior' },
  ])(
    'tira $removed e leva o foco para o campo $side',
    async ({ removed, neighbor }) => {
      await openBuilder({ fields });

      click(`Remover o campo ${removed}`);

      expect(fieldNames()).toEqual(
        namesOf(fields).filter((name) => name !== removed),
      );
      expect(announcement()).toBe(`Campo removido: ${removed}.`);
      expect(document.activeElement).toBe(
        button(`Selecionar o campo ${neighbor}`),
      );
    },
  );

  it('leva o foco para a área do formulário quando não sobra campo', async () => {
    await openBuilder({ fields: [amount] });

    click('Remover o campo Valor aprovado');

    expect(fieldNames()).toEqual([]);
    expect(document.activeElement).toBe(
      screen.getByRole('region', { name: 'Campos a preencher' }),
    );
  });
});

describe('construtor: desfazer e refazer', () => {
  it('desfaz e refaz a mudança feita nos campos', async () => {
    await openBuilder({ fields });
    click('Remover o campo Origem do pedido');

    click('Desfazer');
    const undone = fieldNames();
    click('Refazer');

    expect(undone).toEqual(namesOf(fields));
    expect(fieldNames()).toEqual(['Valor aprovado', 'Observação']);
  });

  it('anuncia o que foi desfeito e o que foi refeito', async () => {
    await openBuilder({ fields });
    click('Remover o campo Origem do pedido');

    click('Desfazer');
    const undone = announcement();
    click('Refazer');

    expect(undone).toBe('Última mudança desfeita.');
    expect(announcement()).toBe('Mudança refeita.');
  });

  it('troca o nó do anúncio quando o texto se repete, para o leitor falar de novo', async () => {
    await openBuilder({ fields });
    click('Incluir Data');
    const first = screen.getByRole('status').firstElementChild;

    click('Remover o campo Campo 4');
    click('Incluir Data');

    const repeated = screen.getByRole('status').firstElementChild;
    expect(repeated?.textContent).toBe(first?.textContent);
    expect(repeated).not.toBe(first);
  });

  it('leva o foco para o formulário quando o botão usado se desliga', async () => {
    await openBuilder({ fields });
    click('Incluir Data');
    button('Desfazer').focus();

    click('Desfazer');

    expect(button('Desfazer').disabled).toBe(true);
    expect(document.activeElement).toBe(
      screen.getByRole('region', { name: 'Campos a preencher' }),
    );
  });

  it('deixa o foco no botão que continua ligado', async () => {
    await openBuilder({ fields });
    click('Incluir Data');
    click('Incluir Número');
    button('Desfazer').focus();

    click('Desfazer');

    expect(document.activeElement).toBe(button('Desfazer'));
  });

  it('mantém o foco na janela quando a prévia está aberta', async () => {
    const { dialog } = await openBuilder({ fields });
    click('Incluir Data');
    fireEvent.click(screen.getByRole('tab', { name: 'Prévia' }));
    button('Desfazer').focus();

    click('Desfazer');

    expect(document.activeElement).not.toBe(document.body);
    expect(dialog.contains(document.activeElement)).toBe(true);
    expect(document.activeElement?.matches(':disabled')).toBe(false);
  });

  it('não muda nada quando o campo arrastado sai do formulário antes de ser solto', async () => {
    await openBuilder({ fields });
    click('Incluir Data');
    const card = button('Selecionar o campo Campo 4').closest(
      'li',
    ) as HTMLElement;
    fireEvent.dragStart(card, {
      dataTransfer: { setData: vi.fn(), effectAllowed: 'none' },
    });
    click('Desfazer');
    const area = screen.getByRole('region', { name: 'Campos a preencher' });

    fireEvent(area, createEvent.drop(area));

    expect(fieldNames()).toEqual(namesOf(fields));
    expect(button('Refazer').disabled).toBe(false);
  });
});
