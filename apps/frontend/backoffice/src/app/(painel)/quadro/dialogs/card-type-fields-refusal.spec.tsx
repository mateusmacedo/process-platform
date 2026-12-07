import { act, screen, within } from '@testing-library/react';

import {
  type Answer,
  change,
  click,
  form,
  renderEditor,
  STATE,
  VALUE,
} from './card-type-fields-test-kit';

describe('CardTypeFieldsEditor ao gravar', () => {
  it('trava as ações e avisa enquanto grava', async () => {
    let release: () => void = () => undefined;
    const hold = new Promise<void>((resolve) => {
      release = resolve;
    });
    renderEditor({ initial: [VALUE, STATE], hold });

    await click('Remover o campo Estado');

    expect(screen.getByRole('status').textContent).toContain(
      'Salvando os campos…',
    );
    expect(
      (
        screen.getByRole('button', {
          name: 'Editar o campo Valor',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
    expect(
      (
        screen.getByRole('button', {
          name: 'Adicionar campo',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);

    await act(async () => {
      release();
      await hold;
    });

    expect(screen.queryByRole('status')).toBeNull();
    expect(screen.queryByText('Estado')).toBeNull();
  });

  it('avisa a gravação sem pôr o indicador de carregamento dentro de um parágrafo', async () => {
    const consoleError = vi
      .spyOn(console, 'error')
      .mockImplementation(() => undefined);
    renderEditor({
      initial: [VALUE, STATE],
      hold: new Promise<void>(() => undefined),
    });

    await click('Remover o campo Estado');

    const notice = screen.getByRole('status');
    expect(notice.textContent).toContain('Salvando os campos…');
    expect(notice.closest('p')).toBeNull();
    expect(consoleError).not.toHaveBeenCalled();
    consoleError.mockRestore();
  });

  it('marca no formulário as partes recusadas do campo e lista no aviso as dos outros', async () => {
    const answer: Answer = () => ({
      message: 'O quadro recusou os dados enviados. Confira e tente de novo.',
      fields: [
        { name: 'properties.prioridade.title', message: 'Rótulo longo.' },
        { name: 'properties.prioridade.type', message: 'Tipo fora.' },
        { name: 'properties.prioridade.enum', message: 'Opções demais.' },
        { name: 'properties.prioridade.default', message: 'Não é opção.' },
        { name: 'properties.prioridade', message: 'Nome fora da regra.' },
        { name: 'properties.valor.title', message: 'Sem rótulo.' },
        { name: 'properties', message: 'No máximo 30 campos.' },
      ],
    });
    renderEditor({ initial: [VALUE], answer });

    await change({ label: 'Rótulo', value: 'Prioridade' });
    await change({ label: 'Formato', value: 'options' });
    await change({ label: 'Opções, uma por linha', value: 'Alta' });
    await click('Adicionar campo');

    const alert = screen.getByRole('alert');
    expect(alert.textContent).toContain(
      'O quadro recusou os dados enviados. Confira e tente de novo.',
    );
    expect(
      within(alert)
        .getAllByRole('listitem')
        .map((item) => item.textContent),
    ).toEqual([
      'Prioridade: Nome fora da regra.',
      'Valor: Sem rótulo.',
      'No máximo 30 campos.',
    ]);
    for (const text of [
      'Rótulo longo.',
      'Tipo fora.',
      'Opções demais.',
      'Não é opção.',
    ]) {
      expect(form().getByText(text)).toBeTruthy();
    }
    expect((form().getByLabelText('Rótulo') as HTMLInputElement).value).toBe(
      'Prioridade',
    );
  });

  it('mostra a recusa sem pontos e tira o aviso ao escolher outro campo para editar', async () => {
    const answer: Answer = () => ({
      message: 'Você não tem permissão para fazer isso neste espaço.',
      fields: [],
    });
    renderEditor({ initial: [VALUE, STATE], answer });

    await click('Descer o campo Valor');

    expect(screen.getByRole('alert').textContent).toBe(
      'Você não tem permissão para fazer isso neste espaço.',
    );
    expect(screen.getByText('Valor')).toBeTruthy();

    await click('Editar o campo Estado');

    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('na recusa de uma remoção, dá o rótulo do campo de cada ponto recusado', async () => {
    const answer: Answer = () => ({
      message: 'O quadro recusou os dados enviados. Confira e tente de novo.',
      fields: [{ name: 'properties.estado.enum', message: 'Lista vazia.' }],
    });
    renderEditor({ initial: [VALUE, STATE], answer });

    await click('Remover o campo Valor');

    expect(
      within(screen.getByRole('alert')).getByRole('listitem').textContent,
    ).toBe('Estado: Lista vazia.');
  });
});
