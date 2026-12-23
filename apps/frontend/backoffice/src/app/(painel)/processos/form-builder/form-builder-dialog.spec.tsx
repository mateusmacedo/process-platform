import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { amount, openBuilder, origin } from './form-builder-test-kit';

const DRAFT_NOTE =
  'As mudanças ficam no rascunho aberto. Salve o rascunho no editor para gravá-las.';
const READ_ONLY_NOTICE =
  'Você só pode ler este processo: o formulário aparece sem edição.';

const fields = [amount, origin];

function tab(name: string): HTMLElement {
  return screen.getByRole('tab', { name });
}

function selectFirstField() {
  fireEvent.click(
    screen.getByRole('button', { name: 'Selecionar o campo Valor aprovado' }),
  );
}

describe('FormBuilderDialog', () => {
  it('abre na montagem, com o nome do bloco no título', async () => {
    const { dialog } = await openBuilder({ fields });

    expect(tab('Montagem').getAttribute('aria-selected')).toBe('true');
    expect(tab('Prévia').getAttribute('aria-selected')).toBe('false');
    expect(
      within(dialog).getByRole('heading', { name: 'Tipos de campo' }),
    ).toBeTruthy();
    expect(
      within(dialog).queryByRole('heading', { name: 'Prévia do formulário' }),
    ).toBeNull();
  });

  it('troca a montagem pela prévia do que a pessoa vai preencher', async () => {
    await openBuilder({ fields });

    fireEvent.click(tab('Prévia'));

    expect(
      screen.getByRole('heading', { name: 'Prévia do formulário' }),
    ).toBeTruthy();
    expect(screen.getByLabelText('Valor aprovado')).toBeTruthy();
    expect(
      screen.queryByRole('heading', { name: 'Tipos de campo' }),
    ).toBeNull();
  });

  it('volta da prévia para a montagem com o campo ainda selecionado', async () => {
    await openBuilder({ fields });
    selectFirstField();
    fireEvent.click(tab('Prévia'));

    fireEvent.click(tab('Montagem'));

    expect(screen.getByLabelText('Nome do campo 1')).toBeTruthy();
  });

  it('em edição, diz que as mudanças ficam no rascunho', async () => {
    await openBuilder({ fields });

    expect(screen.getByText(DRAFT_NOTE)).toBeTruthy();
    expect(screen.queryByText(READ_ONLY_NOTICE)).toBeNull();
  });

  it('em somente leitura, avisa que o formulário aparece sem edição', async () => {
    await openBuilder({ fields, readOnly: true });

    expect(screen.getByText(READ_ONLY_NOTICE)).toBeTruthy();
    expect(screen.queryByText(DRAFT_NOTE)).toBeNull();
  });

  it.each([
    'Incluir Número',
    'Subir o campo Valor aprovado',
    'Descer o campo Valor aprovado',
    'Remover o campo Valor aprovado',
    'Desfazer',
    'Refazer',
  ])('em somente leitura, não tem o botão "%s"', async (name) => {
    await openBuilder({ fields, readOnly: true });

    expect(screen.queryByRole('button', { name })).toBeNull();
  });

  it('em somente leitura, mostra as propriedades do campo desligadas', async () => {
    await openBuilder({ fields, readOnly: true });

    selectFirstField();

    expect(screen.getByLabelText('Nome do campo 1').matches(':disabled')).toBe(
      true,
    );
  });

  it('fecha pelo botão "Fechar"', async () => {
    const { onClose } = await openBuilder({ fields });

    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));

    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('fecha com Escape', async () => {
    const { dialog, onClose } = await openBuilder({ fields });

    fireEvent.keyDown(dialog, { key: 'Escape' });

    await waitFor(() => expect(onClose).toHaveBeenCalled());
  });
});
