import { spawnSync } from 'node:child_process';
import {
  copyFileSync,
  mkdirSync,
  mkdtempSync,
  symlinkSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

import { afterEach, describe, expect, it, vi } from 'vitest';

import {
  checkFlociOnly,
  kindOf,
  runCli,
  scanText,
} from './check-floci-only.mjs';
import { envWithoutRepositoryVars } from './check-instructions.mjs';

const SCRIPT_DIR = dirname(fileURLToPath(import.meta.url));
const SCRIPT = join(SCRIPT_DIR, 'check-floci-only.mjs');
const FITNESS_FUNCTIONS =
  '.agents/skills/skill-evolutionary-architecture/references/fitness-functions.md';

afterEach(() => {
  vi.restoreAllMocks();
});

function write(root, file, content = '') {
  mkdirSync(dirname(join(root, file)), { recursive: true });
  writeFileSync(join(root, file), content);
}

function newRepo(files = {}) {
  const root = mkdtempSync(join(tmpdir(), 'check-floci-only-'));
  spawnSync('git', ['init', '-q'], {
    cwd: root,
    env: envWithoutRepositoryVars('git'),
  });
  for (const [file, content] of Object.entries(files)) {
    write(root, file, content);
  }
  return root;
}

const lines = (...entries) => `${entries.join('\n')}\n`;

const idsOf = (kind, text) =>
  scanText(kind, text).map(({ line, pattern }) => [line, pattern.id]);

describe('kindOf', () => {
  it.each([
    ['project.json', 'json'],
    ['apps/backend/board/project.json', 'json'],
    ['apps/frontend/backoffice/package.json', 'json'],
    ['infra/terraform/envs/local/data/project.json', 'json'],
    ['nx.json', 'json'],
    ['README.md', 'markdown'],
    ['docs/guides/nx-tarefas.md', 'markdown'],
    ['apps/backend/AGENTS.md', 'markdown'],
    ['.agents/rules/security.md', 'markdown'],
    ['.agents/skills/skill-clean-code/SKILL.md', 'markdown'],
    ['tools/container/image.sh', 'shell'],
    ['tools/serverless/src/generators/a/files/executa.sh__tmpl__', 'shell'],
    [
      'tools/serverless/src/generators/service-go/files/common/README.md__tmpl__',
      'markdown',
    ],
    ['infra/local/scripts/temporal-cli.sh', 'shell'],
    ['apps/backend/access/scripts/smoke-local.sh', 'shell'],
    ['apps/backend/run/worker/scripts/smoke-local.sh', 'shell'],
    ['infra/local/scripts/probe-websocket-client.mjs', 'code'],
    ['tools/release/git-tag-version-actions.cjs', 'code'],
    ['tools/serverless/src/index.ts', 'code'],
    ['apps/frontend/backoffice-e2e/playwright.config.mts', 'code'],
  ])('lê %s como %s', (file, kind) => {
    expect(kindOf(file)).toBe(kind);
  });

  it.each([
    'docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md',
    'plans/backend/exemplo.md',
    '.github/skills/nx-workspace/SKILL.md',
    '.agents/skills/nx-workspace/SKILL.md',
    '.agents/skills/monitor-ci/SKILL.md',
    'tools/ai/check-floci-only.mjs',
    'tools/ai/hooks/bash-guard.mjs',
    'tools/ai/hooks/bash-guard.spec.mjs',
    'tools/serverless/src/index.spec.ts',
    'tools/serverless/src/generators/service-go/files/http/main.go__tmpl__',
    'apps/frontend/backoffice/src/app/page.tsx',
    'apps/backend/board/build.gradle',
    'apps/backend/board/src/main.sh',
    'infra/terraform/envs/local/backoffice/main.tf',
    'infra/local/docker-compose.yml',
  ])('não lê %s', (file) => {
    expect(kindOf(file)).toBeNull();
  });
});

describe('scanText: linhas de shell', () => {
  it.each([
    ['pnpm exec next dev -p 3000', 'nextDev'],
    ['cd apps/frontend/backoffice && npx next start', 'nextStart'],
    ['pnpm nx serve backoffice-bff', 'nxServe'],
    ['pnpm nx run backoffice-bff:serve', 'nxServe'],
    ['pnpm nx start backoffice', 'nxStart'],
    ['pnpm nx run backoffice:serve-static', 'nxStart'],
    ['./gradlew :board:quarkusDev', 'quarkusHost'],
    ['pnpm nx run board:quarkusRun', 'quarkusHost'],
    ['quarkus dev', 'quarkusHost'],
    ['go run ./cmd/backoffice-bff', 'goRun'],
    ['PORT=8080 java -jar build/quarkus-app/quarkus-run.jar', 'javaJar'],
    ['docker run -d -p 8080:8080 imagem', 'dockerRun'],
    ['serverless invoke local -f handler', 'invokeLocal'],
    ['pnpm nx run backoffice-bff:invoke-local', 'invokeLocal'],
    ['if docker run imagem; then echo ok; fi', 'dockerRun'],
    ["bash -c 'pnpm nx serve backoffice-bff'", 'nxServe'],
    ["heavy-run 'go run ./cmd/svc'", 'goRun'],
    ['$ pnpm nx serve backoffice-bff', 'nxServe'],
  ])('acha: %s', (command, id) => {
    expect(idsOf('shell', lines(command))).toEqual([[1, id]]);
  });

  it.each([
    'pnpm nx dev backoffice',
    'docker run --rm -i --network process-platform-floci imagem',
    'exec docker run --rm -i imagem',
    'docker ps',
    'go test ./cmd/...',
    'go run ./internal/gen',
    'echo "next dev"',
    "grep -rn 'next dev' docs",
    '# next dev no host',
    'pnpm nx dev backoffice   # (next dev) e BFF no Floci',
    'echo $# argumentos',
    '',
  ])('deixa passar: %s', (command) => {
    expect(scanText('shell', lines(command))).toEqual([]);
  });

  it('só trata # como comentário fora de aspas e sem barra invertida', () => {
    expect(idsOf('shell', lines("echo 'a # b'; next dev"))).toEqual([
      [1, 'nextDev'],
    ]);
    expect(idsOf('shell', lines('echo "a \\" # b"; next dev'))).toEqual([
      [1, 'nextDev'],
    ]);
    expect(idsOf('shell', lines('echo \\# a; next dev'))).toEqual([
      [1, 'nextDev'],
    ]);
    expect(idsOf('shell', lines("echo 'a\\'; next dev # c"))).toEqual([
      [1, 'nextDev'],
    ]);
  });

  it('junta as linhas de continuação e conta pela primeira', () => {
    const text = lines('echo ok', 'docker run \\', '  -d \\', '  imagem');

    expect(idsOf('shell', text)).toEqual([[2, 'dockerRun']]);
    expect(
      scanText('shell', lines('docker run \\', '  --rm \\', '  imagem')),
    ).toEqual([]);
    expect(idsOf('shell', 'docker run -d \\')).toEqual([[1, 'dockerRun']]);
  });

  it('conta um comando uma vez por linha e todos os diferentes', () => {
    expect(idsOf('shell', lines('next dev; next dev'))).toEqual([
      [1, 'nextDev'],
    ]);
    expect(idsOf('shell', lines('next dev && go run ./cmd/svc'))).toEqual([
      [1, 'nextDev'],
      [1, 'goRun'],
    ]);
  });

  it('devolve o motivo do padrão achado', () => {
    const [finding] = scanText('shell', lines('pnpm nx dev x && next start'));

    expect(finding.pattern.reason).toContain('`next start` sobe o painel');
    expect(finding.pattern.reason).toContain('pnpm nx dev backoffice');
  });
});

describe('scanText: blocos de Markdown', () => {
  const doc = (...entries) => lines(...entries);

  it('lê só os blocos de shell e conta a linha do arquivo', () => {
    const text = doc(
      '# Guia',
      '',
      'Em prosa, `next dev` e `go run ./cmd/svc` não valem.',
      '`next dev` no começo da linha e ~ também não valem.',
      '~ nem esta.',
      '',
      '```bash',
      'pnpm nx dev backoffice',
      'pnpm nx serve backoffice-bff   # sobe o BFF',
      '```',
      '',
      '```text',
      'next dev',
      '```',
      '',
      '```yaml',
      'run: next start',
      '```',
    );

    expect(idsOf('markdown', text)).toEqual([[9, 'nxServe']]);
  });

  it.each(['bash', 'Bash', 'sh', 'zsh', 'shell', ''])(
    'lê o bloco com a linguagem "%s"',
    (language) => {
      const text = doc(`\`\`\`${language}`, 'next dev', '```');

      expect(idsOf('markdown', text)).toEqual([[2, 'nextDev']]);
    },
  );

  it('lê a linguagem antes do texto que vem depois dela na cerca', () => {
    const text = doc('```bash title="guia"', 'next dev', '```');

    expect(idsOf('markdown', text)).toEqual([[2, 'nextDev']]);
  });

  it('lê o arquivo com fim de linha CRLF', () => {
    const text =
      '```bash\r\nnext dev\r\n```\r\n\r\n```text\r\nnext start\r\n```\r\n';

    expect(idsOf('markdown', text)).toEqual([[2, 'nextDev']]);
  });

  it('lê o bloco cercado por til', () => {
    expect(idsOf('markdown', doc('~~~sh', 'go run ./cmd/svc', '~~~'))).toEqual([
      [2, 'goRun'],
    ]);
  });

  it('só fecha o bloco com a mesma cerca, do mesmo tamanho e sem texto', () => {
    const text = doc(
      '```bash',
      'pnpm nx serve a',
      '~~~',
      'pnpm nx serve b',
      '```bash',
      'pnpm nx serve c',
      '``` {x}',
      'pnpm nx serve d',
      '````',
      'pnpm nx serve fora',
    );

    expect(idsOf('markdown', text)).toEqual([
      [2, 'nxServe'],
      [4, 'nxServe'],
      [6, 'nxServe'],
      [8, 'nxServe'],
    ]);
  });

  it('não fecha a cerca de quatro com uma de três', () => {
    const text = doc('````', 'next dev', '```', 'next start', '````');

    expect(idsOf('markdown', text)).toEqual([
      [2, 'nextDev'],
      [4, 'nextStart'],
    ]);
  });

  it('lê o bloco de shell que o arquivo deixa aberto', () => {
    expect(idsOf('markdown', doc('```bash', 'pnpm nx serve x'))).toEqual([
      [2, 'nxServe'],
    ]);
    expect(scanText('markdown', doc('```text', 'next dev'))).toEqual([]);
  });

  it('não junta a continuação de um bloco com a do seguinte', () => {
    const text = doc(
      '```bash',
      'docker run \\',
      '```',
      '```bash',
      '--rm',
      '```',
    );

    expect(idsOf('markdown', text)).toEqual([[2, 'dockerRun']]);
  });
});

describe('scanText: código', () => {
  it.each([
    ["const command = 'next dev';", 'nextDev'],
    ['const command = "pnpm nx run x:serve";', 'nxServe'],
    ['const command = `go run ./cmd/svc`;', 'goRun'],
    ['run("bash -c \\"next start\\"");', 'nextStart'],
    ["run('echo \\'x\\' && docker run imagem');", 'dockerRun'],
  ])('acha o comando num texto: %s', (line, id) => {
    expect(idsOf('code', lines(line))).toEqual([[1, id]]);
  });

  it.each([
    "// WHY: não use 'next dev'",
    "/* next dev */ const x = 'a';",
    " * Sobe com 'next dev' no host.",
    "const message = 'não use next dev no host';",
    "const command = 'docker run --rm imagem';",
    'const total = 1 + 2;',
  ])('deixa passar: %s', (line) => {
    expect(scanText('code', lines(line))).toEqual([]);
  });

  it('conta a linha do arquivo', () => {
    const text = lines('const a = 1;', '', "exec('next dev');");

    expect(idsOf('code', text)).toEqual([[3, 'nextDev']]);
  });
});

describe('scanText: JSON do Nx', () => {
  it.each([
    ['"command": "pnpm nx run backoffice-bff:serve"', 'nxServe'],
    ['"commands": ["echo ok", "next dev"]', 'nextDev'],
    ['"dev": "next dev --turbopack",', 'nextDev'],
    ['"command": "bash -c \\"go run ./cmd/svc\\""', 'goRun'],
    ['"serve": {', 'nxServe'],
    ['"serve-static": {', 'nxStart'],
    ['"invoke-local": {', 'invokeLocal'],
    ['"dependsOn": ["^build", "backoffice-bff:serve"]', 'nxServe'],
    ['"dependsOn": ["backoffice-bff:invoke-local"]', 'invokeLocal'],
  ])('acha: %s', (line, id) => {
    expect(idsOf('json', lines(line))).toEqual([[1, id]]);
  });

  it.each([
    '"command": "pnpm nx run infra-local-backoffice:apply && pnpm nx run infra-local-backoffice:smoke"',
    '"dev": {',
    '"serve": "^1.0.0",',
    '"name": "serve",',
    '"description": "o painel sobe com next dev no host",',
    '"dependsOn": ["^build", "board:build"]',
    '"command": "docker run --rm imagem"',
  ])('deixa passar: %s', (line) => {
    expect(scanText('json', lines(line))).toEqual([]);
  });

  it('conta a linha do arquivo', () => {
    const text = lines(
      '{',
      '  "targets": {',
      '    "serve": {',
      '    }',
      '  }',
      '}',
    );

    expect(idsOf('json', text)).toEqual([[3, 'nxServe']]);
  });
});

describe('checkFlociOnly', () => {
  it('lista o que cada arquivo faz de errado, na ordem dos caminhos', () => {
    const root = newRepo({
      'README.md': lines('# Projeto', '```bash', 'pnpm nx serve svc', '```'),
      'apps/svc/project.json': lines('{', '"targets": {', '"serve": {', '}}}'),
      'tools/run.sh': lines('#!/bin/sh', 'exec go run ./cmd/svc'),
      'docs/adr/0001-historia.md': lines('```bash', 'next dev', '```'),
      'src/page.tsx': "const command = 'next dev';\n",
    });

    const { errors, scanned } = checkFlociOnly({ root });

    expect(scanned).toBe(3);
    expect(errors).toHaveLength(3);
    expect(errors[0]).toMatch(
      /^README\.md:3: `nx serve` \(o alvo `serve`\) sobe um serviço no host;.* \(rule floci-only\)$/,
    );
    expect(errors[1]).toMatch(
      /^apps\/svc\/project\.json:3: `nx serve`.* \(rule floci-only\)$/,
    );
    expect(errors[2]).toMatch(
      /^tools\/run\.sh:2: `go run \.\/cmd\/\.\.\.` sobe um serviço Go no host;.* \(rule floci-only\)$/,
    );
  });

  it('aceita um repositório sem o que a rule proíbe', () => {
    const root = newRepo({
      'README.md': lines('```bash', 'pnpm nx dev backoffice', '```'),
      'tools/cli.sh': lines('exec docker run --rm -i imagem'),
    });

    expect(checkFlociOnly({ root })).toEqual({ errors: [], scanned: 2 });
  });

  it('lê os arquivos novos e deixa de fora o que o git ignora', () => {
    const root = newRepo({
      '.gitignore': '.claude/worktrees/\n',
      '.claude/worktrees/outra/README.md': lines('```bash', 'next dev', '```'),
      'README.md': lines('```bash', 'next dev', '```'),
    });
    spawnSync('git', ['add', 'README.md'], {
      cwd: root,
      env: envWithoutRepositoryVars('git'),
    });
    write(root, 'docs/novo.md', lines('```bash', 'next start', '```'));

    const { errors } = checkFlociOnly({ root });

    expect(errors.map((error) => error.split(': ')[0])).toEqual([
      'README.md:2',
      'docs/novo.md:2',
    ]);
  });

  it('deixa passar só o comando da exceção, no arquivo dela', () => {
    const root = newRepo({
      [FITNESS_FUNCTIONS]: lines('```bash', 'docker run -d imagem', '```'),
      'docs/outro.md': lines('```bash', 'docker run -d imagem', '```'),
    });
    write(root, 'docs/mais.md', lines('```bash', 'next dev', '```'));
    write(root, FITNESS_FUNCTIONS, lines('```bash', 'next dev', '```'));

    const { errors } = checkFlociOnly({ root });

    expect(errors.map((error) => error.split(': ')[0])).toEqual([
      `${FITNESS_FUNCTIONS}:2`,
      'docs/mais.md:2',
      'docs/outro.md:2',
    ]);
  });

  it('não lê o que o git lista e não é arquivo comum', () => {
    const root = newRepo({
      'notas/alvo.txt': lines('```bash', 'next dev', '```'),
    });
    mkdirSync(join(root, 'docs'));
    symlinkSync('../notas/alvo.txt', join(root, 'docs/guia.md'));

    expect(checkFlociOnly({ root })).toEqual({ errors: [], scanned: 0 });
  });

  it('devolve erro, e não "ok", quando o git não lista nada', () => {
    const missingGit = checkFlociOnly({ root: newRepo({ a: '' }), git: null });
    const brokenGit = checkFlociOnly({
      root: newRepo({ a: '' }),
      git: '/nao/existe/git',
    });
    const noRepository = checkFlociOnly({
      root: mkdtempSync(join(tmpdir(), 'check-floci-only-sem-git-')),
    });
    const empty = checkFlociOnly({ root: newRepo() });

    expect(missingGit.errors).toEqual([
      'git não encontrado nas pastas do sistema',
    ]);
    expect(brokenGit.errors).toEqual(['git ls-files falhou (código null)']);
    expect(noRepository.errors).toEqual(['git ls-files falhou (código 128)']);
    expect(empty.errors).toEqual(['git ls-files não listou nenhum arquivo']);
    expect(
      [missingGit, brokenGit, noRepository, empty].map(
        ({ scanned }) => scanned,
      ),
    ).toEqual([0, 0, 0, 0]);
  });
});

describe('runCli', () => {
  it('imprime o resumo e devolve 0 quando não há problema', () => {
    const log = vi.fn();
    const logError = vi.fn();
    const root = newRepo({ 'README.md': lines('# Projeto') });

    const code = runCli({ root, log, logError });

    expect(code).toBe(0);
    expect(log).toHaveBeenCalledExactlyOnceWith(
      'check-floci-only: ok (1 arquivos conferidos)',
    );
    expect(logError).not.toHaveBeenCalled();
  });

  it('imprime o cabeçalho e um item por problema e devolve 1', () => {
    const log = vi.fn();
    const logError = vi.fn();
    const root = newRepo({
      'README.md': lines('```bash', 'next dev', '```'),
    });

    const code = runCli({ root, log, logError });

    expect(code).toBe(1);
    expect(logError.mock.calls).toEqual([
      ['check-floci-only: 1 problema(s)\n'],
      [expect.stringMatching(/^- README\.md:2: `next dev` sobe o painel/)],
    ]);
    expect(log).not.toHaveBeenCalled();
  });

  it('escreve no console quando nenhuma saída é injetada', () => {
    const log = vi.spyOn(console, 'log').mockImplementation(() => {});
    const error = vi.spyOn(console, 'error').mockImplementation(() => {});
    const clean = newRepo({ 'README.md': lines('# Projeto') });
    const bad = newRepo({ 'README.md': lines('```sh', 'next dev', '```') });

    expect(runCli({ root: clean })).toBe(0);
    expect(runCli({ root: bad })).toBe(1);

    expect(log).toHaveBeenCalledTimes(1);
    expect(error).toHaveBeenCalledTimes(2);
  });
});

// WHY: o script calcula a raiz a partir do próprio caminho (`../..`) e importa
// módulos irmãos, então o teste copia todos para `<raiz>/tools/ai` de um
// repositório temporário.
function installScript(root) {
  const files = [
    'check-cli.mjs',
    'check-floci-only.mjs',
    'check-instructions.mjs',
    'hooks/bash-guard.mjs',
  ];
  for (const file of files) {
    const target = join(root, 'tools/ai', file);
    mkdirSync(dirname(target), { recursive: true });
    copyFileSync(join(SCRIPT_DIR, file), target);
  }
  return join(root, 'tools/ai/check-floci-only.mjs');
}

describe('entrada de linha de comando', () => {
  function runScript(script) {
    return spawnSync(process.execPath, [script], { encoding: 'utf8' });
  }

  it('imprime o resumo no stdout e sai com 0 quando não há problema', () => {
    const root = newRepo({ 'README.md': lines('# Projeto') });

    const result = runScript(installScript(root));

    expect(result.status).toBe(0);
    expect(result.stdout).toBe(
      'check-floci-only: ok (3 arquivos conferidos)\n',
    );
    expect(result.stderr).toBe('');
  });

  it('imprime os problemas no stderr e sai com 1', () => {
    const root = newRepo({
      'README.md': lines('```bash', 'pnpm nx serve svc', '```'),
    });

    const result = runScript(installScript(root));

    expect(result.status).toBe(1);
    expect(result.stdout).toBe('');
    expect(result.stderr).toMatch(
      /^check-floci-only: 1 problema\(s\)\n\n- README\.md:2: `nx serve`/,
    );
  });

  it('não varre nem imprime nada quando o módulo é só importado', () => {
    const code = `await import(${JSON.stringify(pathToFileURL(SCRIPT).href)})`;

    const result = spawnSync(
      process.execPath,
      ['--input-type=module', '-e', code],
      { encoding: 'utf8' },
    );

    expect(result.status).toBe(0);
    expect(result.stdout).toBe('');
    expect(result.stderr).toBe('');
  });
});
