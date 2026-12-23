import { saveFile } from './save-file';

describe('saveFile', () => {
  it('grava o conteúdo com o nome e libera o endereço depois', () => {
    vi.useFakeTimers();
    const create = vi.fn(() => 'blob:1');
    const revoke = vi.fn();
    vi.stubGlobal('URL', { createObjectURL: create, revokeObjectURL: revoke });
    const clicked: string[] = [];
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(function record(this: HTMLAnchorElement) {
        clicked.push(`${this.download} ${this.href}`);
      });

    saveFile({ blob: new Blob(['abc']), fileName: 'contrato.pdf' });

    expect(clicked).toEqual(['contrato.pdf blob:1']);
    expect(revoke).not.toHaveBeenCalled();
    vi.runAllTimers();
    expect(revoke).toHaveBeenCalledWith('blob:1');
    click.mockRestore();
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });
});
