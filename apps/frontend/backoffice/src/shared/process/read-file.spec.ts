import { readAsBase64, readAsDataUrl } from './read-file';

describe('leitura do arquivo', () => {
  const file = new File(['abc'], 'a.txt', { type: 'text/plain' });

  it('lê como data URL e como base64', async () => {
    expect(await readAsDataUrl(file)).toBe('data:text/plain;base64,YWJj');
    expect(await readAsBase64(file)).toBe('YWJj');
  });

  it('rejeita quando o navegador não lê', async () => {
    const read = vi
      .spyOn(FileReader.prototype, 'readAsDataURL')
      .mockImplementation(function fail(this: FileReader) {
        this.onerror?.(new ProgressEvent('error') as ProgressEvent<FileReader>);
      });
    await expect(readAsDataUrl(file)).rejects.toThrow('could not read a.txt');
    read.mockRestore();
  });
});
