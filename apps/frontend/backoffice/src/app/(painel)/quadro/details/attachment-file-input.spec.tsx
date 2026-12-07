import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { MAX_ATTACHMENT_BYTES } from '../model/attachments';
import { AttachmentFileInput } from './attachment-file-input';

/** Um leitor de arquivo que falha ao ler, como o navegador com o arquivo removido do disco. */
class FailingReader {
  onload: (() => void) | null = null;
  onerror: (() => void) | null = null;
  error = new Error('sem leitura');

  readAsDataURL(): void {
    this.onerror?.();
  }
}

/** Um leitor de arquivo que termina sem o `data:` URL. */
class EmptyReader {
  onload: (() => void) | null = null;
  onerror: (() => void) | null = null;
  result: string | null = null;

  readAsDataURL(): void {
    this.onload?.();
  }
}

function choose(file: File): void {
  fireEvent.change(screen.getByLabelText('Anexar arquivo'), {
    target: { files: [file] },
  });
}

describe('AttachmentFileInput', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('lê o arquivo pequeno e o entrega com o nome e o tamanho', async () => {
    const onAdd = vi.fn();
    render(<AttachmentFileInput onAdd={onAdd} />);

    choose(new File(['abc'], 'nota.txt', { type: 'text/plain' }));

    await waitFor(() =>
      expect(onAdd).toHaveBeenCalledWith({
        name: 'nota.txt',
        url: expect.stringMatching(/^data:text\/plain;base64,/),
        size: 3,
      }),
    );
  });

  it('recusa o arquivo acima do limite com o texto do serviço, sem ler', () => {
    const onAdd = vi.fn();
    render(<AttachmentFileInput onAdd={onAdd} />);
    const big = new File(['x'], 'grande.pdf');
    Object.defineProperty(big, 'size', { value: MAX_ATTACHMENT_BYTES + 1 });

    choose(big);

    expect(
      screen.getByText(BOARD_ERROR_MESSAGES.attachment_too_large),
    ).toBeTruthy();
    expect(onAdd).not.toHaveBeenCalled();
  });

  it.each([
    ['falha', FailingReader],
    ['termina sem o arquivo', EmptyReader],
  ])('avisa quando a leitura do arquivo %s', async (_name, reader) => {
    vi.stubGlobal('FileReader', reader);
    const onAdd = vi.fn();
    render(<AttachmentFileInput onAdd={onAdd} />);

    choose(new File(['abc'], 'nota.txt'));

    expect(
      await screen.findByText('Não foi possível ler o arquivo nota.txt.'),
    ).toBeTruthy();
    expect(onAdd).not.toHaveBeenCalled();
  });

  it('não faz nada quando a escolha vem sem arquivo', () => {
    const onAdd = vi.fn();
    render(<AttachmentFileInput onAdd={onAdd} />);

    fireEvent.change(screen.getByLabelText('Anexar arquivo'), {
      target: { files: [] },
    });

    expect(onAdd).not.toHaveBeenCalled();
  });
});
