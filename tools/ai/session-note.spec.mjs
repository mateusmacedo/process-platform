import { execFileSync } from 'node:child_process';
import {
  chmodSync,
  existsSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';

import {
  blocksOf,
  declaredIssues,
  main,
  mainCheckout,
  pluginWriter,
  RESUME_GUIDE,
  SessionNoteError,
  saveBlock,
  trackOnGitHub,
  withBlock,
  worktreeIssues,
} from './session-note.mjs';

const WRITTEN_AT = '2026-12-24 16:00';

function nothingToTrack() {
  return { changed: [], problems: [] };
}

function emptyRoot() {
  return mkdtempSync(join(tmpdir(), 'session-note-'));
}

function noteOf(root) {
  return readFileSync(join(root, '.remember', 'remember.md'), 'utf8');
}

function seedNote(root, text) {
  mkdirSync(join(root, '.remember'), { recursive: true });
  writeFileSync(join(root, '.remember', 'remember.md'), text);
}

/** Um gravador de plugin de mentira: grava o que recebe e responde como o de verdade. */
function fakePlugin({ configDir, version, answer, marketplace = 'official' }) {
  const folder = join(
    configDir,
    'plugins',
    'cache',
    marketplace,
    'remember',
    version,
    'scripts',
  );
  mkdirSync(folder, { recursive: true });
  const script = join(folder, 'write-handoff.sh');
  writeFileSync(script, `#!/bin/sh\n${answer}\n`);
  chmodSync(script, 0o755);
  return script;
}

const WRITES_LIKE_THE_PLUGIN =
  'mkdir -p .remember && cat > .remember/remember.md && echo "Wrote handoff to: $PWD/.remember/remember.md"';

describe('withBlock', () => {
  it('abre a nota vazia com o roteiro e o bloco da sessão', () => {
    const text = withBlock({
      text: '',
      session: 'jarvis',
      body: '## Estado\n\ntudo certo',
      writtenAt: WRITTEN_AT,
    });

    expect(text).toBe(
      `${RESUME_GUIDE}\n\n# Sessão jarvis\n\nGravado em ${WRITTEN_AT}.\n\n## Estado\n\ntudo certo\n`,
    );
  });

  it('troca só o bloco da própria sessão e mantém o da outra como estava', () => {
    const first = withBlock({
      text: '',
      session: 'friday',
      body: 'partes 9 e 15\n\n- item com `código`',
      writtenAt: '2026-12-24 15:00',
    });
    const second = withBlock({
      text: first,
      session: 'jarvis',
      body: 'partes 1 a 5',
      writtenAt: WRITTEN_AT,
    });
    const third = withBlock({
      text: second,
      session: 'jarvis',
      body: 'partes 1 a 5, pacote 2',
      writtenAt: '2026-12-24 17:00',
    });

    const blocks = blocksOf(third);
    expect([...blocks.keys()]).toEqual(['friday', 'jarvis']);
    expect(blocks.get('friday')).toBe(
      'Gravado em 2026-12-24 15:00.\n\npartes 9 e 15\n\n- item com `código`',
    );
    expect(blocks.get('jarvis')).toBe(
      'Gravado em 2026-12-24 17:00.\n\npartes 1 a 5, pacote 2',
    );
  });

  it('guarda como bloco anterior a nota que ainda não tinha blocos', () => {
    const text = withBlock({
      text: '# Handoff\n\n## State\nnota antiga\n',
      session: 'jarvis',
      body: 'estado novo',
      writtenAt: WRITTEN_AT,
    });

    const blocks = blocksOf(text);
    expect(blocks.get('anterior')).toBe('# Handoff\n\n## State\nnota antiga');
    expect(blocks.get('jarvis')).toContain('estado novo');
  });

  it('não repete o roteiro nem cria bloco anterior numa nota já em blocos', () => {
    const once = withBlock({
      text: '',
      session: 'jarvis',
      body: 'a',
      writtenAt: WRITTEN_AT,
    });
    const twice = withBlock({
      text: once,
      session: 'jarvis',
      body: 'a',
      writtenAt: WRITTEN_AT,
    });

    expect(twice).toBe(once);
  });

  it.each([
    ['Jarvis', 'nome de sessão inválido'],
    ['', 'nome de sessão inválido'],
    ['com espaço', 'nome de sessão inválido'],
  ])('recusa o nome de sessão %j', (session, message) => {
    expect(() =>
      withBlock({ text: '', session, body: 'x', writtenAt: WRITTEN_AT }),
    ).toThrow(message);
  });

  it('recusa o bloco vazio e o bloco que abriria outro bloco', () => {
    expect(() =>
      withBlock({ text: '', session: 'jarvis', body: ' \n', writtenAt: '' }),
    ).toThrow(SessionNoteError);
    expect(() =>
      withBlock({
        text: '',
        session: 'jarvis',
        body: 'estado\n# Sessão friday\nfalso',
        writtenAt: '',
      }),
    ).toThrow('não pode ter linha');
  });
});

describe('saveBlock', () => {
  it('grava direto no arquivo fixo quando não há plugin de notas', () => {
    const root = emptyRoot();

    const saved = saveBlock({
      root,
      session: 'jarvis',
      body: 'estado',
      writtenAt: WRITTEN_AT,
      script: null,
    });

    expect(saved.file).toBe(join(root, '.remember', 'remember.md'));
    expect(saved.sessions).toEqual(['jarvis']);
    expect(noteOf(root)).toContain('# Sessão jarvis');
    expect(
      existsSync(join(root, '.remember', 'tmp', 'session-note.lock')),
    ).toBe(false);
  });

  it('mantém o bloco da outra sessão e guarda a versão anterior da nota', () => {
    const root = emptyRoot();
    saveBlock({
      root,
      session: 'friday',
      body: 'dela',
      writtenAt: '2026-12-24 15:00',
      script: null,
    });
    const before = noteOf(root);

    const saved = saveBlock({
      root,
      session: 'jarvis',
      body: 'meu',
      writtenAt: WRITTEN_AT,
      script: null,
    });

    expect(saved.sessions).toEqual(['friday', 'jarvis']);
    expect(blocksOf(noteOf(root)).get('friday')).toBe(
      'Gravado em 2026-12-24 15:00.\n\ndela',
    );
    expect(
      readFileSync(
        join(root, '.remember', 'tmp', 'remember.previous.md'),
        'utf8',
      ),
    ).toBe(before);
  });

  it('grava pelo plugin de notas quando ele existe', () => {
    const root = emptyRoot();
    const script = fakePlugin({
      configDir: emptyRoot(),
      version: '0.43.1',
      answer: WRITES_LIKE_THE_PLUGIN,
    });
    seedNote(root, '# Handoff\nantiga\n');

    saveBlock({
      root,
      session: 'jarvis',
      body: 'estado',
      writtenAt: WRITTEN_AT,
      script,
    });

    expect([...blocksOf(noteOf(root)).keys()]).toEqual(['anterior', 'jarvis']);
  });

  it('falha, e solta a trava, quando o plugin recusa ou grava em outro lugar', () => {
    const root = emptyRoot();
    const refusing = fakePlugin({
      configDir: emptyRoot(),
      version: '1.0.0',
      answer: 'cat > /dev/null; echo "REFUSED: sem destino" >&2; exit 1',
    });
    const elsewhere = fakePlugin({
      configDir: emptyRoot(),
      version: '1.0.0',
      answer: 'cat > /dev/null; echo "Wrote handoff to: /outro/lugar.md"',
    });
    const block = { root, session: 'jarvis', body: 'x', writtenAt: WRITTEN_AT };

    expect(() => saveBlock({ ...block, script: refusing })).toThrow(
      'REFUSED: sem destino',
    );
    expect(() => saveBlock({ ...block, script: elsewhere })).toThrow(
      'não gravou em',
    );
    expect(saveBlock({ ...block, script: null }).sessions).toEqual(['jarvis']);
  });

  it('desiste quando outra gravação segura a trava', () => {
    const root = emptyRoot();
    mkdirSync(join(root, '.remember', 'tmp', 'session-note.lock'), {
      recursive: true,
    });

    expect(() =>
      saveBlock({
        root,
        session: 'jarvis',
        body: 'x',
        writtenAt: WRITTEN_AT,
        script: null,
        lockAttempts: 2,
      }),
    ).toThrow('outra gravação segura a nota');
  });
});

describe('pluginWriter', () => {
  it('escolhe a versão mais nova do plugin instalado', () => {
    const configDir = emptyRoot();
    fakePlugin({ configDir, version: '0.9.2', answer: 'true' });
    const newest = fakePlugin({ configDir, version: '0.43.1', answer: 'true' });
    fakePlugin({ configDir, version: '0.43', answer: 'true' });
    mkdirSync(join(configDir, 'plugins', 'cache', 'outro', 'sem-notas'), {
      recursive: true,
    });

    expect(pluginWriter(configDir)).toBe(newest);
  });

  it('aceita a mesma versão em dois catálogos e versão sem número', () => {
    const configDir = emptyRoot();
    fakePlugin({ configDir, version: 'local', answer: 'true' });
    fakePlugin({ configDir, version: '1.2.0', answer: 'true' });
    fakePlugin({
      configDir,
      version: '1.2.0',
      answer: 'true',
      marketplace: 'outro',
    });

    expect(pluginWriter(configDir)).toContain(join('remember', '1.2.0'));
  });

  it('devolve nulo sem o plugin', () => {
    expect(pluginWriter(emptyRoot())).toBeNull();
  });
});

describe('mainCheckout', () => {
  it('acha a raiz do checkout principal a partir de uma worktree', () => {
    const root = emptyRoot();
    const git = (...args) => execFileSync('git', args, { cwd: root });
    git('init', '--quiet', '--initial-branch', 'main');
    git(
      '-c',
      'user.name=t',
      '-c',
      'user.email=t@t',
      'commit',
      '--quiet',
      '--allow-empty',
      '-m',
      'x',
    );
    const worktree = join(root, 'wt');
    git('worktree', 'add', '--quiet', worktree, '-b', 'outra');

    expect(mainCheckout(worktree)).toBe(root);
    expect(mainCheckout(root)).toBe(root);
  });
});

describe('declaredIssues', () => {
  it.each([
    ['Issues em andamento: #322, #334', [322, 334]],
    ['estado\n- Issues em andamento: #365\nfim', [365]],
    ['Issues em andamento: nenhuma', []],
    ['Issues em andamento: a combinar', null],
    ['sem a linha, só #322', null],
  ])('lê %j', (body, expected) => {
    expect(declaredIssues(body)).toEqual(expected);
  });
});

describe('worktreeIssues', () => {
  it('acha a issue da branch de cada worktree', () => {
    const root = emptyRoot();
    const git = (...args) => execFileSync('git', args, { cwd: root });
    git('init', '--quiet', '--initial-branch', 'main');
    git(
      '-c',
      'user.name=t',
      '-c',
      'user.email=t@t',
      'commit',
      '--quiet',
      '--allow-empty',
      '-m',
      'x',
    );
    git('worktree', 'add', '--quiet', join(root, 'a'), '-b', 'fix/GH-12-nome');
    git('worktree', 'add', '--quiet', join(root, 'b'), '-b', 'outra');

    expect(worktreeIssues(root)).toEqual([12]);
  });
});

describe('main', () => {
  function run(overrides) {
    const out = [];
    const errors = [];
    const code = main({
      script: null,
      now: new Date(2026, 11, 24, 16, 5),
      track: nothingToTrack,
      issuesOf: () => [],
      log: (line) => out.push(line),
      logError: (line) => errors.push(line),
      ...overrides,
    });
    return { code, out, errors };
  }

  it('grava o bloco lido da entrada e diz as sessões da nota', () => {
    const root = emptyRoot();

    const { code, out } = run({
      args: ['--session', 'jarvis'],
      readBody: () => 'Issues em andamento: nenhuma',
      root,
    });

    expect(code).toBe(0);
    expect(out[1]).toBe('sessões na nota: jarvis');
    expect(noteOf(root)).toContain('Gravado em 2026-12-24 16:05.');
  });

  it('põe em andamento as issues do bloco e as das worktrees, sem repetir', () => {
    const asked = [];

    const { code, out } = run({
      args: ['--session', 'jarvis'],
      readBody: () => 'Issues em andamento: #322, #334',
      root: emptyRoot(),
      issuesOf: () => [322, 365],
      track: ({ numbers }) => {
        asked.push(...numbers);
        return { changed: [334], problems: [] };
      },
    });

    expect(code).toBe(0);
    expect(asked).toEqual([322, 334, 365]);
    expect(out[2]).toBe('issues postas em andamento: #334');
  });

  it('grava a nota e devolve 1 quando falta a linha das issues', () => {
    const root = emptyRoot();

    const { code, errors } = run({
      args: ['--session', 'jarvis'],
      readBody: () => 'estado',
      root,
    });

    expect(code).toBe(1);
    expect(noteOf(root)).toContain('estado');
    expect(errors[0]).toContain('falta no bloco a linha');
  });

  it('grava a nota e devolve 1 quando o GitHub falha', () => {
    const root = emptyRoot();

    const { code, errors } = run({
      args: ['--session', 'jarvis'],
      readBody: () => 'Issues em andamento: #322',
      root,
      track: () => ({ changed: [], problems: ['#322: sem rede'] }),
    });

    expect(code).toBe(1);
    expect(noteOf(root)).toContain('#322');
    expect(errors[0]).toContain('#322: sem rede');
  });

  it('mostra o uso sem o nome da sessão', () => {
    const { code, errors } = run({ args: [], root: emptyRoot() });

    expect(code).toBe(2);
    expect(errors[0]).toContain('Uso: node tools/ai/session-note.mjs');
  });

  it('resolve sozinho a raiz, o plugin e a hora quando ninguém os informa', () => {
    const errors = [];

    const code = main({ args: [], logError: (line) => errors.push(line) });

    expect(code).toBe(2);
    expect(errors).toHaveLength(1);
  });

  it('devolve 1 com o motivo quando o bloco é recusado', () => {
    const { code, errors } = run({
      args: ['--session', 'jarvis'],
      readBody: () => '',
      root: emptyRoot(),
    });

    expect(code).toBe(1);
    expect(errors[0]).toBe('session-note: o bloco da sessão veio vazio');
  });

  it('deixa passar o erro que não é da nota', () => {
    expect(() =>
      run({
        args: ['--session', 'jarvis'],
        readBody: () => {
          throw new TypeError('entrada quebrada');
        },
        root: emptyRoot(),
      }),
    ).toThrow(TypeError);
  });
});

describe('trackOnGitHub', () => {
  const work = { numbers: [], now: new Date('2026-12-30T12:00:00Z') };

  it('relata a divergência de qualquer issue aberta', () => {
    const github = {
      readOpenIssuesProgress: () => [
        {
          number: 7,
          status: 'Todo',
          item: { status: 'In Progress', startDate: '2026-12-30' },
        },
      ],
    };

    expect(trackOnGitHub(work, github)).toEqual({
      changed: [],
      problems: ['#7: Status Todo na issue e In Progress no Project'],
    });
  });

  it('relata a conferência que falhou', () => {
    const github = {
      readOpenIssuesProgress: () => {
        throw new Error('GitHub fora do ar');
      },
    };

    expect(trackOnGitHub(work, github).problems).toEqual(['GitHub fora do ar']);
  });
});
