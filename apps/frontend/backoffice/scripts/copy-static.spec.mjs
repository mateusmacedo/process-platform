// @vitest-environment node

import { cpSync, readdirSync } from 'node:fs';

vi.mock('node:fs', () => ({ cpSync: vi.fn(), readdirSync: vi.fn() }));

const entry = (isFile) => ({ isFile: () => isFile });

describe('cópia dos estáticos da versão', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    vi.resetModules();
  });

  it('copia os arquivos da versão para a pasta dividida e registra quantos foram', async () => {
    const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);
    vi.mocked(readdirSync).mockReturnValue([
      entry(false),
      entry(true),
      entry(true),
    ]);

    await import('./copy-static.mjs');

    expect(cpSync).toHaveBeenCalledExactlyOnceWith(
      expect.stringMatching(/\/backoffice\/\.next\/static$/),
      '/assets',
      { recursive: true },
    );
    expect(log).toHaveBeenCalledOnce();
    expect(JSON.parse(log.mock.calls[0][0])).toEqual({
      time: expect.any(String),
      level: 'info',
      message: 'Estáticos da versão copiados',
      files: 2,
    });
  });

  it('não registra a cópia que falhou', async () => {
    const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);
    vi.mocked(cpSync).mockImplementation(() => {
      throw new Error('ENOSPC');
    });

    await expect(import('./copy-static.mjs')).rejects.toThrow('ENOSPC');

    expect(log).not.toHaveBeenCalled();
  });
});
