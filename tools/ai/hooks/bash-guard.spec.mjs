import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

import { describe, expect, it } from 'vitest';

import {
  blockedReasons,
  commandsIn,
  createsIssueOrPr,
  decide,
  hostServerIn,
  main,
  REASONS,
  tokenize,
} from './bash-guard.mjs';

const SCRIPT = fileURLToPath(new URL('./bash-guard.mjs', import.meta.url));

const bash = (command) => ({ tool_name: 'Bash', tool_input: { command } });

describe('tokenize', () => {
  it('resolve aspas, escapes entre aspas duplas e continuação de linha', () => {
    expect(tokenize('echo "a \\"b\\"" \'c d\'e \\\nf')).toEqual([
      'echo',
      'a "b"',
      'c de',
      'f',
    ]);
  });

  it('trata ;, &, |, parênteses, crase e $( como separadores', () => {
    const separators = tokenize('a;b&&c||d|e(f)`g`$(h)').filter(
      (token) => typeof token !== 'string',
    );
    expect(separators).toHaveLength(12);
  });
});

describe('commandsIn', () => {
  it('separa os comandos encadeados e tira os prefixos que não são o programa', () => {
    expect(
      commandsIn('cd x && GH_TOKEN=y timeout 60 node a.mjs; (ls) | wc -l'),
    ).toEqual([['cd', 'x'], ['node', 'a.mjs'], ['ls'], ['wc', '-l']]);
  });

  it('lê o comando que um shell, o heavy-run ou o eval executam entre aspas', () => {
    expect(commandsIn("bash -lc 'pnpm nx test a'")).toContainEqual([
      'pnpm',
      'nx',
      'test',
      'a',
    ]);
    expect(commandsIn('zsh -c "make x"')).toContainEqual(['make', 'x']);
    expect(
      commandsIn("flock /tmp/trava ~/.claude/bin/heavy-run './gradlew test'"),
    ).toContainEqual(['./gradlew', 'test']);
    expect(commandsIn("eval 'git status'")).toContainEqual(['git', 'status']);
  });

  it('não lê como comando o texto entre aspas de outro programa', () => {
    expect(commandsIn('grep -rn "gradlew test" docs')).toEqual([
      ['grep', '-rn', 'gradlew test', 'docs'],
    ]);
  });

  it('ignora shell sem comando e para na profundidade máxima', () => {
    expect(commandsIn('bash -c')).toEqual([['bash', '-c']]);
    expect(commandsIn('bash script.sh')).toEqual([['bash', 'script.sh']]);
    const deep = 'eval \'eval "eval x"\'';
    expect(commandsIn(deep, 3)).toEqual([['eval', 'eval "eval x"']]);
  });
});

describe('corpo de heredoc', () => {
  const lines = (...entries) => entries.join('\n');
  const body = 'Suba o painel com `next dev` no host.';

  it.each([
    ["<<'EOF'", lines("cat > nota.md <<'EOF'", body, 'EOF')],
    ['<<"EOF"', lines('cat > nota.md <<"EOF"', body, 'EOF')],
    ['<<\\EOF', lines('cat > nota.md <<\\EOF', body, 'EOF')],
    [
      "<<-'EOF' com o delimitador indentado",
      lines("cat <<-'EOF'", `\t${body}`, '\tEOF'),
    ],
    ['uma atribuição antes do comando', lines("A=1; cat <<'EOF'", body, 'EOF')],
    [
      'uma linha ligada por barra invertida antes do heredoc',
      lines('cat > nota.md \\', "  <<'EOF'", body, 'EOF'),
    ],
  ])('lê como texto o corpo de %s', (_name, command) => {
    expect(blockedReasons(command)).toEqual([]);
  });

  it('não regride a mensagem de commit com aspas escapadas no corpo', () => {
    const commit = lines(
      "git commit -m \"$(cat <<'EOF'",
      'fix: \\"run `next dev` first\\" is wrong',
      'EOF',
      ')"',
    );
    expect(blockedReasons(commit)).toEqual([]);
  });

  it('lê a barra invertida solta no fim do texto como uma palavra', () => {
    expect(commandsIn('ls \\')).toEqual([['ls', '\\']]);
  });

  it('tira só o corpo e continua lendo o comando depois do delimitador', () => {
    expect(commandsIn(lines("cat <<'EOF'", body, 'EOF', 'ls -l'))).toEqual([
      ['cat', '<<EOF'],
      ['ls', '-l'],
    ]);
  });

  it.each([
    ['um shell que lê o heredoc', lines("bash <<'EOF'", 'next dev', 'EOF')],
    [
      'o heredoc com pipe para um shell',
      lines("cat <<'EOF' | bash", 'next dev', 'EOF'),
    ],
    [
      'o heavy-run que lê o heredoc',
      lines("heavy-run <<'EOF'", 'next dev', 'EOF'),
    ],
    [
      'o heredoc sem aspas, em que a crase executa',
      lines('cat <<EOF', body, 'EOF'),
    ],
    [
      'o comando perigoso depois do delimitador',
      lines("cat <<'EOF'", 'texto', 'EOF', 'next dev'),
    ],
    [
      'o heredoc sem a linha de fechamento',
      lines("cat <<'EOF'", 'texto', 'next dev'),
    ],
    ['o here-string', lines("cat <<<'texto'", 'next dev')],
    [
      'um shell depois de um prefixo com opção',
      lines("sudo -u root bash <<'EOF'", 'next dev', 'EOF'),
    ],
    [
      'um shell depois do env com opção',
      lines("env -i bash <<'EOF'", 'next dev', 'EOF'),
    ],
    [
      'um shell depois do nice com argumento',
      lines("nice -n 5 sh <<'EOF'", 'next dev', 'EOF'),
    ],
    [
      'um shell depois de uma palavra-chave',
      lines("if true; then bash <<'EOF'", 'next dev', 'EOF', 'fi'),
    ],
    [
      'o pipe que segue na linha de baixo',
      lines("cat <<'EOF' |", 'next dev', 'EOF', 'bash'),
    ],
    [
      'o shell numa linha ligada por barra invertida ao heredoc',
      lines('bash -s \\', "  <<'EOF'", 'next dev', 'EOF'),
    ],
    [
      'o pipe para um shell numa linha ligada por barra invertida',
      lines("cat <<'EOF' | \\", '  bash', 'next dev', 'EOF'),
    ],
    ['o ksh que lê o heredoc', lines("ksh <<'EOF'", 'next dev', 'EOF')],
    ['o fish que lê o heredoc', lines("fish <<'EOF'", 'next dev', 'EOF')],
    ['o csh que lê o heredoc', lines("csh <<'EOF'", 'next dev', 'EOF')],
    ['o tcsh que lê o heredoc', lines("tcsh <<'EOF'", 'next dev', 'EOF')],
    ['o su que lê o heredoc', lines("su <<'EOF'", 'next dev', 'EOF')],
    [
      'o sudo su que lê o heredoc',
      lines("sudo su root <<'EOF'", 'next dev', 'EOF'),
    ],
  ])('continua negando %s', (_name, command) => {
    expect(blockedReasons(command)).toContain(REASONS.hostServer);
  });
});

describe('criação de issue e PR', () => {
  it.each([
    'gh issue create --title x --body y',
    'gh pr create --assignee @me --fill',
    'cd /repo && gh pr create --title x',
    'GH_TOKEN=x gh issue create -t x',
    'gh -R mateusmacedo/process-platform issue create -t x',
    '(gh pr create -t x)',
    'echo ok; command gh issue create -t x',
    "bash -c 'cd /repo && gh pr create -t x'",
    'zsh -c "gh issue create -t x"',
    'gh api repos/mateusmacedo/process-platform/issues -f title=x',
    'gh api --method POST /repos/o/r/pulls --input body.json',
    'gh api -X POST repos/o/r/pulls',
    "gh api graphql -f query='mutation { createIssue(input: {}) { issue { id } } }'",
    'gh api graphql -F query=@q.graphql -f q="createPullRequest"',
  ])('nega: %s', (command) => {
    expect(createsIssueOrPr(command)).toBe(true);
    expect(blockedReasons(command)).toEqual([REASONS.issueOrPr]);
  });

  it.each([
    'gh issue view 21',
    'gh issue create --help',
    'gh pr create -h',
    'gh pr list --state open',
    'gh api repos/o/r/issues',
    'gh api -X GET repos/o/r/issues -f state=open',
    'gh api repos/o/r/issues/21/labels -f labels[]=Bug',
    'gh api -X PATCH repos/o/r/issues/21 -f state=closed',
    'gh api graphql -f query="query { viewer { login } }"',
    'node tools/ai/github/issue-create.mjs --title x',
    'node tools/ai/github/pr-create.mjs --issue 21',
    'git commit -m "document gh pr create"',
    'grep -rn "gh issue create" docs',
    undefined,
  ])('deixa passar: %s', (command) => {
    expect(createsIssueOrPr(command)).toBe(false);
    expect(blockedReasons(command)).toEqual([]);
  });
});

describe('cache do Nx', () => {
  it.each([
    'pnpm nx test board --skip-nx-cache',
    'NX_DAEMON=false pnpm nx run-many -t test --skip-nx-cache=true',
    "bash -c 'pnpm nx affected -t lint --skip-nx-cache'",
    'cd x && zsh -c "pnpm nx test a --skip-nx-cache"; echo fim',
  ])('nega: %s', (command) => {
    expect(blockedReasons(command)).toEqual([REASONS.skipNxCache]);
  });

  it.each(['pnpm nx test board', 'pnpm nx run-many -t test --skip-nx-cache-x'])(
    'deixa passar: %s',
    (command) => {
      expect(blockedReasons(command)).toEqual([]);
    },
  );
});

describe('daemon do Gradle', () => {
  it.each([
    './gradlew :board:test',
    './gradlew build',
    './gradlew -Pcoverage :board-core:jacocoTestCoverageVerification',
    './gradlew check',
    './gradlew spotlessApply',
    './gradlew dependencies --write-locks',
    './gradlew resolveAndLockAll',
    'gradle test',
    'cd apps && ../gradlew :access:test',
    'GRADLE_OPTS=-Xmx1g ./gradlew test',
    "flock /tmp/trava ~/.claude/bin/heavy-run './gradlew :board:test'",
    "bash -c 'cd /repo && ./gradlew spotlessCheck'",
    'zsh -c "./gradlew build"',
    'timeout 900 ./gradlew test; echo fim',
  ])('nega: %s', (command) => {
    expect(blockedReasons(command)).toEqual([REASONS.gradleDaemon]);
  });

  it.each([
    './gradlew :board:test --no-daemon',
    "flock /tmp/trava ~/.claude/bin/heavy-run './gradlew :board:test --no-daemon'",
    './gradlew spotlessApply && ./gradlew --stop',
    './gradlew --stop',
    './gradlew projects',
    './gradlew tasks --all',
    'grep -rn "gradlew test" docs',
  ])('deixa passar: %s', (command) => {
    expect(blockedReasons(command)).toEqual([]);
  });
});

describe('laço de espera com pgrep', () => {
  it.each([
    'until ! pgrep -f "nx test" > /dev/null; do sleep 5; done',
    'while pgrep -f gradlew; do sleep 2; done; echo fim',
    'while pgrep -af "heavy-run"\ndo sleep 2\ndone',
    "bash -c 'until ! pgrep -fl vitest; do sleep 1; done'",
  ])('nega: %s', (command) => {
    expect(blockedReasons(command)).toEqual([REASONS.pgrepLoop]);
  });

  it.each([
    'pgrep -fa heavy-run',
    'until grep -q PRONTO saida.log; do sleep 2; done',
    "timeout 600 sh -c 'until grep -q PRONTO saida.log; do sleep 2; done'",
    'while read linha; do echo "$linha"; done < arquivo',
    'until pgrep vitest; do sleep 1; done',
  ])('deixa passar: %s', (command) => {
    expect(blockedReasons(command)).toEqual([]);
  });
});

describe('servidor no host', () => {
  it.each([
    'next dev',
    'pnpm exec next dev -p 3000',
    'cd apps/frontend/backoffice && npx next start',
    'node_modules/.bin/next dev',
    'pnpm nx serve backoffice-bff',
    'pnpm nx run backoffice-bff:serve',
    'pnpm nx run backoffice-bff:serve:production',
    'pnpm nx start backoffice',
    'pnpm nx run backoffice:start',
    'pnpm nx run backoffice:serve-static',
    'pnpm nx backoffice-bff:serve',
    'pnpm nx run-many -t serve',
    'pnpm nx run-many --target serve',
    'pnpm nx run-many --targets=build,serve',
    'pnpm nx run-many -t build serve -p a',
    './gradlew :board:quarkusDev',
    'gradle quarkusRun --no-daemon',
    './gradlew :run:quarkusRemoteDev',
    'pnpm nx run board:quarkusDev',
    'pnpm nx run-many -t quarkusRun',
    'quarkus dev',
    'go run ./cmd/backoffice-bff',
    '(cd apps/backend/x && go run -race ./cmd/x)',
    'PORT=8080 java -jar apps/backend/board/build/quarkus-app/quarkus-run.jar',
    'docker run -d -p 8080:8080 imagem',
    'sudo docker run imagem',
    'docker container run imagem',
    'serverless invoke local -f handler',
    'sls invoke local',
    'pnpm nx invoke-local backoffice-bff',
    'pnpm nx run backoffice-bff:invoke-local --function=handler',
    'if docker run imagem; then echo ok; fi',
    "bash -c 'pnpm nx serve backoffice-bff'",
    "flock /tmp/trava ~/.claude/bin/heavy-run 'go run ./cmd/svc'",
  ])('nega: %s', (command) => {
    expect(blockedReasons(command)).toEqual([REASONS.hostServer]);
  });

  it.each([
    'pnpm nx dev backoffice',
    'pnpm nx docker:run run-worker',
    'pnpm nx run run-worker:docker:run',
    'pnpm nx run-many -t test lint -p serve-x',
    'pnpm nx run-many -t build --parallel=3',
    'pnpm nx show project backoffice-bff --json',
    'docker run --rm -i --network process-platform-floci imagem',
    'exec docker run --rm -i imagem',
    'docker run -d --rm --name x imagem',
    'docker run --rm=true imagem',
    'docker ps',
    'docker build -t imagem .',
    'docker compose up -d',
    'next build',
    'quarkus build',
    './gradlew tasks --all',
    './gradlew :board:quarkusBuild --no-daemon',
    'go test ./cmd/...',
    'go build ./cmd/svc',
    'go run ./tools/gen',
    'java -jar tools/ferramenta.jar',
    'serverless deploy --stage floci',
    'serverless invoke --function handler',
    'rg quarkusDev docs',
    'grep -rn "next dev" docs',
    'git commit -m "drop next dev from the guide"',
    'then',
  ])('deixa passar: %s', (command) => {
    expect(blockedReasons(command)).toEqual([]);
  });

  it('devolve o padrão achado, com o motivo, e nada quando não casa', () => {
    expect(hostServerIn(['pnpm', 'exec', 'next', 'dev'])).toMatchObject({
      id: 'nextDev',
      reason: expect.stringContaining('pnpm nx dev backoffice'),
    });
    expect(hostServerIn(['then'])).toBeNull();
    expect(hostServerIn(['ls'])).toBeNull();
  });
});

describe('decide', () => {
  it('nega com a orientação de cada regra violada', () => {
    expect(
      decide(bash('./gradlew test && pnpm nx test a --skip-nx-cache')),
    ).toEqual({
      hookSpecificOutput: {
        hookEventName: 'PreToolUse',
        permissionDecision: 'deny',
        permissionDecisionReason: `${REASONS.skipNxCache}\n${REASONS.gradleDaemon}`,
      },
    });
  });

  it('não opina fora da ferramenta Bash nem em comando liberado', () => {
    expect(
      decide({ tool_name: 'Read', tool_input: { command: 'gh pr create' } }),
    ).toBeNull();
    expect(decide(bash('gh pr view 22'))).toBeNull();
    expect(decide(null)).toBeNull();
  });
});

describe('main', () => {
  it('devolve o JSON de negação ou nada', () => {
    expect(
      JSON.parse(main(JSON.stringify(bash('gh issue create -t x')))),
    ).toEqual(decide(bash('gh issue create -t x')));
    expect(main(JSON.stringify(bash('ls')))).toBe('');
    expect(main('não é JSON')).toBe('');
  });

  it('funciona como hook pela entrada padrão', () => {
    const denied = spawnSync(process.execPath, [SCRIPT], {
      input: JSON.stringify(bash('./gradlew test')),
      encoding: 'utf8',
    });
    expect(denied.status).toBe(0);
    expect(
      JSON.parse(denied.stdout).hookSpecificOutput.permissionDecision,
    ).toBe('deny');

    const allowed = spawnSync(process.execPath, [SCRIPT], {
      input: JSON.stringify(bash('gh pr view 22')),
      encoding: 'utf8',
    });
    expect(allowed.status).toBe(0);
    expect(allowed.stdout).toBe('');
  });
});
