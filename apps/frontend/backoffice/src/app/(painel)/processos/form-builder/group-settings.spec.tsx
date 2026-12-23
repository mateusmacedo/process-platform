import { fireEvent, screen } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import {
  change,
  input,
  issueOf,
  openBuilder,
  problemOf,
} from './form-builder-test-kit';

const partners: StepField = {
  id: 'partners',
  label: 'Sócios',
  type: 'group',
  required: false,
  fields: [
    { id: 'name', label: 'Nome', type: 'text', required: true },
    { id: 'document', label: 'Documento', type: 'text', required: false },
  ],
};

function click(name: string | RegExp) {
  fireEvent.click(screen.getByRole('button', { name }));
}

function button(name: string): HTMLButtonElement {
  return screen.getByRole<HTMLButtonElement>('button', { name });
}

function select(name: string) {
  click(`Selecionar o campo ${name}`);
}

function names(): string[] {
  return screen
    .getAllByLabelText<HTMLInputElement>(/^Nome do subcampo/)
    .map((element) => element.value);
}

async function openPartners(fields: readonly StepField[] = [partners]) {
  await openBuilder({ fields });
  select('Sócios');
}

describe('grupo que se repete no construtor', () => {
  it('nasce pela paleta com um subcampo de texto', async () => {
    await openBuilder({ fields: [] });

    click('Incluir Grupo que se repete');

    expect(names()).toEqual(['Campo 1']);
    expect(input('Tipo do subcampo Campo 1').value).toBe('text');
    expect(screen.getByText('Grupo que se repete, 1 subcampo')).toBeTruthy();
    expect(screen.queryByLabelText(/^Valor inicial/)).toBeNull();
  });

  it('a troca de tipo para grupo cria um subcampo, e a volta o descarta', async () => {
    await openBuilder({
      fields: [{ id: 'a', label: 'Obs', type: 'text', required: false }],
    });
    select('Obs');

    change({ name: 'Tipo do campo Obs', value: 'group' });
    expect(names()).toEqual(['Campo 1']);

    change({ name: 'Tipo do campo Obs', value: 'text' });
    expect(screen.queryByLabelText(/^Nome do subcampo/)).toBeNull();
  });

  it('pede ao menos uma linha quando é obrigatório', async () => {
    await openPartners();

    fireEvent.click(input('Pelo menos uma linha no campo Sócios'));

    expect(
      screen.getByText('Grupo que se repete, 2 subcampos, obrigatório'),
    ).toBeTruthy();
  });

  it('acrescenta um subcampo, leva o foco até ele e avisa', async () => {
    await openPartners();

    click('Acrescentar subcampo');

    expect(names()).toEqual(['Nome', 'Documento', 'Campo 3']);
    expect(document.activeElement?.tagName).toBe('LI');
    expect(screen.getByText('Subcampo incluído na posição 3.')).toBeTruthy();
  });

  it('renomeia, troca o tipo e escreve as opções de um subcampo', async () => {
    await openPartners();

    change({ name: 'Nome do subcampo 2', value: 'Perfil' });
    change({ name: 'Tipo do subcampo Perfil', value: 'choice' });

    expect(problemOf('Opções do subcampo Perfil')).toBe(
      'Escreva ao menos uma opção.',
    );
    change({ name: 'Opções do subcampo Perfil', value: 'Admin\nSócio' });
    expect(input('Opções do subcampo Perfil').value).toBe('Admin\nSócio');
    expect(input('Chave nas expressões do subcampo Perfil').placeholder).toBe(
      'perfil',
    );
  });

  it('marca o subcampo obrigatório e grava a chave escrita', async () => {
    await openPartners();

    fireEvent.click(input('Subcampo Documento obrigatório'));
    change({
      name: 'Chave nas expressões do subcampo Documento',
      value: 'doc',
    });

    expect(input('Subcampo Documento obrigatório').checked).toBe(true);
    expect(input('Chave nas expressões do subcampo Documento').value).toBe(
      'doc',
    );
  });

  it('muda a ordem pelos botões e mantém o foco', async () => {
    await openPartners();

    expect(button('Subir o subcampo Nome').disabled).toBe(true);
    click('Descer o subcampo Nome');

    expect(names()).toEqual(['Documento', 'Nome']);
    expect(document.activeElement).toBe(button('Subir o subcampo Nome'));
    expect(screen.getByText('Nome foi para a posição 2 de 2.')).toBeTruthy();

    click('Subir o subcampo Nome');
    expect(names()).toEqual(['Nome', 'Documento']);
  });

  it('remove um subcampo num passo que o desfazer devolve', async () => {
    await openPartners();

    click('Remover o subcampo Nome');
    expect(names()).toEqual(['Documento']);

    click(/Desfazer/);
    expect(names()).toEqual(['Nome', 'Documento']);
  });

  it('desfaz a digitação de um subcampo sem levar a do outro', async () => {
    await openPartners();

    change({ name: 'Nome do subcampo 1', value: 'Razão' });
    change({ name: 'Nome do subcampo 2', value: 'CPF' });
    click(/Desfazer/);

    expect(names()).toEqual(['Razão', 'Documento']);
  });

  it('sem nenhum subcampo, pede um e leva o foco ao botão de acrescentar', async () => {
    await openPartners([
      { ...partners, fields: (partners.fields ?? []).slice(0, 1) },
    ]);

    click('Remover o subcampo Nome');

    expect(screen.getByText('Acrescente ao menos um subcampo.')).toBeTruthy();
    expect(document.activeElement).toBe(button('Acrescentar subcampo'));
  });

  it('no teto, desliga o botão e diz por quê', async () => {
    const fields = Array.from({ length: 10 }, (_, index): StepField => {
      const id = `f${index}`;
      return { id, label: id, type: 'text', required: false };
    });

    await openPartners([{ ...partners, fields }]);

    expect(button('Acrescentar subcampo').disabled).toBe(true);
    expect(
      screen.getByText('O grupo já tem 10 subcampos, o máximo.'),
    ).toBeTruthy();
  });

  it('aponta o tipo que o grupo não aceita', async () => {
    await openPartners([
      {
        ...partners,
        fields: [
          { id: 'x', label: 'Notas', type: 'long-text', required: false },
        ],
      },
    ]);

    expect(problemOf('Tipo do subcampo Notas')).toBe(
      'O grupo não aceita este tipo. Escolha outro.',
    );
  });

  it('mostra o que o servidor aponta no grupo, sem repetir o que outro controle mostra', async () => {
    await openBuilder({
      fields: [partners],
      issues: [
        issueOf({ key: 'codigo-novo:partners:step', message: 'Do grupo.' }),
        issueOf({
          key: 'field-key-reserved:step:partners',
          message: 'Da chave.',
        }),
      ],
    });
    select('Sócios');

    expect(screen.getByText('Do grupo.')).toBeTruthy();
    expect(screen.getAllByText('Da chave.')).toHaveLength(1);
  });

  it('mostra a chave ruim no subcampo dela, sem marcar a chave do grupo', async () => {
    await openBuilder({
      fields: [partners],
      issues: [
        issueOf({
          key: 'field-key-repeated:step:document',
          message: 'Chave repetida.',
        }),
        issueOf({
          key: 'subfield-initial:document:step',
          message: 'Sem valor inicial.',
        }),
      ],
    });
    select('Sócios');

    expect(problemOf('Chave nas expressões do subcampo Documento')).toBe(
      'Chave repetida.',
    );
    expect(screen.getByText('Sem valor inicial.')).toBeTruthy();
    expect(
      input('Chave nas expressões do campo Sócios').getAttribute(
        'aria-invalid',
      ),
    ).not.toBe('true');
  });

  it('em somente leitura, não oferece mudar os subcampos', async () => {
    await openBuilder({ fields: [partners], readOnly: true });
    select('Sócios');

    expect(
      screen.queryByRole('button', { name: 'Acrescentar subcampo' }),
    ).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Remover o subcampo Nome' }),
    ).toBeNull();
  });
});
