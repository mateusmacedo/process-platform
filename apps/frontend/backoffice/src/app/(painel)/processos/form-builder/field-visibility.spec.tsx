import { fireEvent, screen, within } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import { amount, issueOf, openBuilder } from './form-builder-test-kit';

const kind: StepField = {
  id: 'kind',
  label: 'Tipo de pessoa',
  type: 'choice',
  required: false,
  options: ['PF', 'PJ'],
};

const document: StepField = {
  id: 'document',
  label: 'CNPJ',
  type: 'text',
  required: true,
};

const ruled: StepField = {
  ...document,
  visibleWhen: 'formulario.tipo == "PJ"',
};

const keyed: StepField = { ...kind, key: 'tipo' };

const EXPRESSION = 'Expressão que mostra o campo CNPJ';

function expression(): HTMLInputElement {
  return screen.getByRole<HTMLInputElement>('textbox', {
    name: EXPRESSION,
    hidden: true,
  });
}

function keyOf(name: string): HTMLInputElement {
  return screen.getByRole<HTMLInputElement>('textbox', {
    name: `Chave nas expressões do campo ${name}`,
  });
}

function click(role: string, name: string | RegExp) {
  fireEvent.click(screen.getByRole(role, { name }));
}

function select(name: string) {
  click('button', `Selecionar o campo ${name}`);
}

function type(element: HTMLElement, value: string) {
  fireEvent.change(element, { target: { value } });
}

function choose(label: string, value: string) {
  type(combo(label), value);
}

function combo(label: string) {
  return screen.getByRole('combobox', { name: label });
}

function descriptionOf(element: HTMLElement): string {
  const id = element.getAttribute('aria-describedby');
  return id === null
    ? ''
    : (element.ownerDocument.getElementById(id)?.textContent ?? '');
}

describe('Quando mostrar no construtor', () => {
  it('explica por que o primeiro campo não tem o que escolher', async () => {
    await openBuilder({ fields: [kind, document] });
    select('Tipo de pessoa');

    expect(screen.getByText(/É o primeiro campo/)).toBeDefined();
    expect(screen.queryByRole('radio')).toBeNull();
  });

  it('monta a regra, grava a chave do campo citado e desfaz num passo', async () => {
    await openBuilder({ fields: [kind, document] });
    select('CNPJ');
    click('radio', 'Só quando...');
    choose('Campo que decide se CNPJ aparece', 'kind');
    choose('Valor da regra do campo CNPJ', 'PJ');

    expect(expression().value).toBe('formulario.tipo_de_pessoa == "PJ"');
    expect(
      screen.getAllByText(/Aparece quando Tipo de pessoa for igual a PJ\./)[0],
    ).toBeDefined();
    expect(screen.getByText(/só é cobrado quando aparece/)).toBeDefined();
    expect(screen.getByText('Condicional')).toBeDefined();

    click('button', /Desfazer/);

    expect(screen.queryByText('Condicional')).toBeNull();
    select('Tipo de pessoa');
    expect(keyOf('Tipo de pessoa').value).toBe('');
  });

  it('só monta a regra de texto depois do valor, e guarda o que é digitado', async () => {
    await openBuilder({ fields: [{ ...keyed, type: 'text' }, document] });
    select('CNPJ');
    click('radio', 'Só quando...');
    choose('Campo que decide se CNPJ aparece', 'kind');
    expect(screen.queryByText('Condicional')).toBeNull();

    const value = screen.getByRole<HTMLInputElement>('textbox', {
      name: 'Valor da regra do campo CNPJ',
    });
    type(value, 'São ');
    expect(value.value).toBe('São ');
    type(value, 'São Paulo');
    choose('Comparação da regra do campo CNPJ', '!=');

    expect(value.value).toBe('São Paulo');
    expect(expression().value).toBe('formulario.tipo != "São Paulo"');
  });

  it('mantém o foco no botão ao trocar de opção', async () => {
    await openBuilder({ fields: [keyed, document] });
    select('CNPJ');
    const when = screen.getByRole('radio', { name: 'Só quando...' });
    when.focus();
    fireEvent.click(when);

    expect(when.ownerDocument.activeElement).toBe(when);
    expect(when.isConnected).toBe(true);
  });

  it('diz que falta completar a escolha e o que vale até lá', async () => {
    await openBuilder({ fields: [keyed, document] });
    select('CNPJ');
    click('radio', 'Só quando...');
    const cited = combo('Campo que decide se CNPJ aparece');
    expect(descriptionOf(cited)).toMatch(/o campo aparece sempre/);

    choose('Campo que decide se CNPJ aparece', 'kind');
    choose('Valor da regra do campo CNPJ', 'PJ');
    expect(descriptionOf(cited)).toBe('');

    choose('Valor da regra do campo CNPJ', '');
    expect(descriptionOf(cited)).toMatch(/vale a regra anterior/);
    expect(expression().value).toBe('formulario.tipo == "PJ"');
  });

  it('pede só outra opção quando a da regra saiu da lista', async () => {
    const renamedOption = { ...keyed, options: ['PF', 'Empresa '] };
    await openBuilder({ fields: [renamedOption, ruled] });
    select('CNPJ');

    expect(screen.getAllByText(/espera a opção "PJ"/)[0]).toBeDefined();
    choose('Valor da regra do campo CNPJ', 'Empresa');

    expect(expression().value).toBe('formulario.tipo == "Empresa"');
    expect(screen.queryByText(/espera a opção/)).toBeNull();
  });

  it('volta a mostrar sempre', async () => {
    await openBuilder({ fields: [keyed, ruled] });
    select('CNPJ');
    click('radio', 'Sempre');

    expect(screen.queryByText('Condicional')).toBeNull();
    expect(
      screen.getByRole<HTMLInputElement>('radio', { name: 'Sempre' }).checked,
    ).toBe(true);
  });

  it('aceita a expressão escrita e a preserva ao trocar o tipo', async () => {
    await openBuilder({ fields: [keyed, document] });
    select('CNPJ');
    click('radio', 'Só quando...');
    fireEvent.click(screen.getByText('Escrever a expressão'));
    type(expression(), 'has(formulario.tipo) || true');
    choose('Tipo do campo CNPJ', 'number');

    expect(expression().value).toBe('has(formulario.tipo) || true');
    expect(
      screen.getAllByText('Aparece conforme uma regra escrita.')[0],
    ).toBeDefined();
  });

  it('mantém a regra ligada quando a chave citada muda', async () => {
    await openBuilder({ fields: [keyed, ruled] });
    select('Tipo de pessoa');
    type(keyOf('Tipo de pessoa'), 'tipo_x');
    select('CNPJ');

    expect(expression().value).toBe('formulario.tipo_x == "PJ"');
  });

  it('mostra no campo o problema que a validação aponta', async () => {
    await openBuilder({
      fields: [keyed, ruled],
      issues: [
        issueOf({
          key: 'field-visibility:step:document',
          message: 'A regra cita um campo que não serve.',
        }),
      ],
    });
    select('CNPJ');

    expect(
      screen.getByText('A regra cita um campo que não serve.'),
    ).toBeDefined();
    expect(screen.getByText('Confira este campo')).toBeDefined();
  });

  it('mantém o foco ao tirar a regra do primeiro campo', async () => {
    await openBuilder({ fields: [ruled, keyed] });
    select('CNPJ');
    click('radio', 'Sempre');

    expect(screen.getByRole('radio', { name: 'Sempre' })).toBeDefined();
  });

  it('avisa no cartão quando o campo citado passa para depois', async () => {
    await openBuilder({ fields: [keyed, ruled] });
    click('button', 'Subir o campo CNPJ');

    expect(screen.getAllByText(/que vem depois deste campo/)[0]).toBeDefined();
  });

  it('só mostra a regra para quem não pode editar', async () => {
    await openBuilder({ fields: [keyed, ruled, amount], readOnly: true });
    select('CNPJ');
    const group = screen.getByRole('group', { name: 'Quando mostrar' });

    expect(
      within(group).getByRole('radio', { name: 'Sempre' }).matches(':disabled'),
    ).toBe(true);
    expect(combo('Campo que decide se CNPJ aparece').matches(':disabled')).toBe(
      true,
    );
  });

  it.each([
    ['escrita', keyed],
    ['sugerida pelo nome', { ...kind, label: 'Tipo' }],
  ])('a prévia segue a regra com a chave %s', async (_, cited) => {
    await openBuilder({ fields: [cited, ruled] });
    click('tab', 'Prévia');
    const preview = screen.getByRole('region', {
      name: 'Prévia do formulário',
    });
    const answer = await within(preview).findByRole('combobox', {
      name: /^Tipo/,
    });
    expect(within(preview).queryByRole('textbox')).toBeNull();

    type(answer, 'PJ');

    expect(await within(preview).findByRole('textbox')).toBeDefined();
  });
});
