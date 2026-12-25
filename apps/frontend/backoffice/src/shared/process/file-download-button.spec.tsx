import { act, fireEvent, render, screen } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeTaskApi } from '@/shared/api/task-api-fake';

import { FileDownloadButton } from './file-download-button';
import { saveFile } from './save-file';

vi.mock('./save-file', () => ({ saveFile: vi.fn() }));

const file = {
  fileId: 'f-1',
  taskId: 'r.t',
  name: 'nota.pdf',
  mediaType: 'application/pdf',
  size: 2048,
};

async function download(api: ReturnType<typeof fakeTaskApi>) {
  render(
    <PanelApiProvider value={{ tasks: api } as never}>
      <FileDownloadButton workspaceId="w-1" file={file} />
    </PanelApiProvider>,
  );
  await act(async () =>
    fireEvent.click(screen.getByRole('button', { name: 'Baixar nota.pdf' })),
  );
}

describe('FileDownloadButton', () => {
  it('baixa pelo task e salva com o nome do arquivo', async () => {
    const api = fakeTaskApi();

    await download(api);

    expect(api.downloads).toEqual([
      { workspaceId: 'w-1', taskId: 'r.t', fileId: 'f-1' },
    ]);
    expect(saveFile).toHaveBeenCalledWith(
      expect.objectContaining({ fileName: 'nota.pdf' }),
    );
  });

  it('mostra por que não baixou', async () => {
    const api = fakeTaskApi();
    api.failNext('downloadFile', failed({ kind: 'not-found', status: 404 }));

    await download(api);

    expect(screen.getByRole('alert').textContent).toBe(
      'O arquivo não está mais disponível.',
    );
  });

  it('usa a mensagem do serviço de tarefas nas outras falhas', async () => {
    const api = fakeTaskApi();
    api.failNext('downloadFile', failed({ kind: 'network' }));

    await download(api);

    expect(screen.getByRole('alert').textContent).not.toBe(
      'O arquivo não está mais disponível.',
    );
  });
});

describe('FileDownloadButton durante o download', () => {
  it('mostra o tamanho fora do botão, não perde o foco e não baixa duas vezes', async () => {
    const api = {
      ...fakeTaskApi(),
      downloadFile: vi.fn(() => new Promise<never>(() => undefined)),
    };
    await download(api);
    const button = screen.getByRole('button', { name: 'Baixar nota.pdf' });
    button.focus();

    await act(async () => fireEvent.click(button));

    expect(button.textContent).toBe('Baixar');
    expect(screen.getByText('(2 KB)')).toBeTruthy();
    expect(button.getAttribute('aria-busy')).toBe('true');
    expect(document.activeElement).toBe(button);
    expect(api.downloadFile).toHaveBeenCalledTimes(1);
  });
});
