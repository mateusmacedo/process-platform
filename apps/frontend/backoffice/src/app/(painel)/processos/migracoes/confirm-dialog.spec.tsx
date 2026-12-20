import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmDialog } from './confirm-dialog';

const DIALOG_PROPS = {
  visible: true,
  count: 3,
  fromVersion: 1,
  toVersion: 2,
  submitting: false,
  refusal: null,
  onCancel: () => undefined,
  onConfirm: () => undefined,
};

describe('ConfirmDialog', () => {
  it('diz que a migração não volta atrás e a quantidade de execuções', () => {
    render(<ConfirmDialog {...DIALOG_PROPS} />);

    expect(screen.getByText(/A migração não volta atrás/)).toBeTruthy();
    expect(screen.getByText(/Serão migradas 3 execuções/)).toBeTruthy();
  });

  it('usa o singular com uma só execução', () => {
    render(<ConfirmDialog {...DIALOG_PROPS} count={1} />);

    expect(screen.getByText(/Será migrada 1 execução da versão/)).toBeTruthy();
  });

  it('mantém o confirmar desabilitado até marcar a caixa "Entendo"', () => {
    const onConfirm = vi.fn();
    render(<ConfirmDialog {...DIALOG_PROPS} onConfirm={onConfirm} />);
    const confirm = screen.getByRole('button', { name: 'Migrar 3 execuções' });

    expect((confirm as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(screen.getByLabelText(/Entendo/));

    expect((confirm as HTMLButtonElement).disabled).toBe(false);
    fireEvent.click(confirm);
    expect(onConfirm).toHaveBeenCalledOnce();
  });

  it('mostra a recusa da confirmação', () => {
    render(
      <ConfirmDialog
        {...DIALOG_PROPS}
        refusal={{ kind: 'other', text: 'O servidor encontrou um problema.' }}
      />,
    );

    expect(screen.getByText('O servidor encontrou um problema.')).toBeTruthy();
  });
});
