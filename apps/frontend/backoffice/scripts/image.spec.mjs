/**
 * Prova a imagem de produção do painel: sobe containers descartáveis, sem rede e sem porta publicada, confere cada
 * promessa da imagem e os remove. Roda por `pnpm nx docker:test backoffice`, que a constrói antes.
 */
import assert from 'node:assert/strict';
import { execFile, execFileSync, spawn } from 'node:child_process';
import { afterEach, describe, it } from 'node:test';
import { setTimeout as sleep } from 'node:timers/promises';
import { promisify } from 'node:util';
import { JSDOM } from 'jsdom';

const run = promisify(execFile);

const IMAGE = execFileSync(
  'bash',
  ['tools/container/image.sh', 'ref', 'backoffice'],
  { encoding: 'utf8' },
).trim();
const VERSION = IMAGE.slice(IMAGE.lastIndexOf(':') + 1);
const NONROOT_UID = '65532';
const START_LIMIT_MS = 30_000;
const OPEN_REQUESTS = 20;
const FAKE_TOKEN = 'eyJhbGciOiJub25lIn0.token-falso';
/** O tempo que o servidor espera antes de escrever um erro que não é de um pedido, com folga. */
const LOG_SETTLE_MS = 2_000;
const HTTPS_ONLY_HEADER = 'strict-transport-security';
const SECURITY_HEADERS = [
  'x-content-type-options',
  'referrer-policy',
  'permissions-policy',
  'content-security-policy',
];
/** Node encerrado pelo Next depois de um SIGTERM atendido: 128 mais o número do sinal. */
const SIGTERM_EXIT_CODE = 143;

/** WHY: o container roda travado como em produção: sem escrita em disco, sem privilégio extra e sem rede. */
const HARDENED = [
  '--rm',
  '--network=none',
  '--read-only',
  '--cap-drop=ALL',
  '--security-opt=no-new-privileges',
];

const running = new Set();

afterEach(async () => {
  for (const container of running) {
    await run('docker', ['stop', '--time=1', container]).catch(() => undefined);
  }
  running.clear();
});

function environmentArgs(environment) {
  return Object.entries(environment).flatMap(([name, value]) => [
    '--env',
    `${name}=${value}`,
  ]);
}

async function docker(...args) {
  const { stdout } = await run('docker', args, { maxBuffer: 16 * 1024 * 1024 });
  return stdout.trim();
}

/** Roda um script de Node num container à parte, dentro da rede do painel, que não tem saída nem porta no host. */
function clientOf(container, script) {
  return spawn('docker', [
    'run',
    '--rm',
    '--interactive',
    `--network=container:${container}`,
    IMAGE,
    '--input-type=module',
    '--eval',
    script,
  ]);
}

async function outputOf(child) {
  let output = '';
  child.stdout.on('data', (chunk) => {
    output += chunk;
  });
  child.stderr.on('data', (chunk) => {
    output += chunk;
  });
  await new Promise((resolve) => child.on('close', resolve));
  return output;
}

/**
 * O status, os cabeçalhos e o corpo da resposta do painel a um pedido.
 *
 * WHY: pelo `node:http`, e não pelo `fetch`, que troca o `Host` pedido pelo do endereço.
 */
async function request(container, path, headers = {}) {
  const script = `
    import { get } from 'node:http';
    import { text } from 'node:stream/consumers';
    const options = { host: '127.0.0.1', port: 3000, path: '${path}', headers: ${JSON.stringify(headers)} };
    const response = await new Promise((resolve, reject) => {
      get(options, resolve).on('error', reject);
    });
    console.log(JSON.stringify({
      status: response.statusCode,
      headers: response.headers,
      body: await text(response),
    }));`;
  return JSON.parse(await outputOf(clientOf(container, script)));
}

/**
 * Pedidos que o servidor já começou a ler e que só terminam quando a entrada do cliente fecha.
 *
 * WHY: em andamento é o pedido que o servidor já leu; a conexão que ele ainda não leu cai no encerramento, e disso
 * cuida o balanceador, que para de mandar pedidos antes do sinal. A resposta a um pedido posterior prova a leitura dos
 * anteriores, sem depender do tempo.
 */
function openRequests(container) {
  return clientOf(
    container,
    `
    import { once } from 'node:events';
    import { connect } from 'node:net';
    import { text } from 'node:stream/consumers';
    const open = async () => {
      const socket = connect(3000, '127.0.0.1');
      await once(socket, 'connect');
      socket.write('GET /entrar HTTP/1.1\\r\\nHost: localhost:3000\\r\\nConnection: close\\r\\n');
      return socket;
    };
    const finish = async (socket) => {
      const answer = text(socket).catch((error) => error.code);
      socket.write('\\r\\n');
      const page = await answer;
      const complete = page.startsWith('HTTP/1.1 200') && page.includes('</html>');
      return complete ? 'completo' : 'cortado: ' + page.slice(0, 80);
    };
    const sockets = await Promise.all(Array.from({ length: ${OPEN_REQUESTS} }, open));
    await fetch('http://127.0.0.1:3000/health');
    console.log('em andamento');
    await text(process.stdin);
    const results = await Promise.all(sockets.map(finish));
    console.log(results.join('\\n'));`,
  );
}

async function answersHealth(container) {
  try {
    const { status } = await request(container, '/health');
    return status === 200;
  } catch {
    return false;
  }
}

async function startPanel(environment = {}) {
  const container = await docker(
    'run',
    '--detach',
    ...HARDENED,
    ...environmentArgs(environment),
    IMAGE,
  );
  running.add(container);
  const deadline = Date.now() + START_LIMIT_MS;
  while (!(await answersHealth(container))) {
    assert.ok(Date.now() < deadline, 'o painel não respondeu em /health');
    await sleep(200);
  }
  return container;
}

function visibleText(html) {
  const { document } = new JSDOM(html).window;
  for (const script of document.querySelectorAll('script')) {
    script.remove();
  }
  return document.body.textContent.replaceAll(/\s+/g, ' ');
}

/** WHY: a barreira do servidor confere só a presença do cookie; com um qualquer, o painel entrega a tela. */
async function footerOf(container) {
  const { body } = await request(container, '/', {
    cookie: 'bo_access=qualquer',
  });
  return visibleText(body);
}

/**
 * Faz o servidor falhar ao desenhar uma tela, com um token falso em todo lugar que o pedido permite.
 *
 * WHY: o cabeçalho com que o navegador diz ao Next em que tela está, mal formado, é um erro que o servidor não trata, e
 * dispensa uma rota de teste dentro da imagem.
 */
async function provokeServerError(container, requestId) {
  const headers = {
    authorization: `Bearer ${FAKE_TOKEN}`,
    cookie: `bo_access=${FAKE_TOKEN}`,
    'next-router-state-tree': `{${FAKE_TOKEN}`,
    rsc: '1',
    'x-request-id': requestId,
  };
  const script = `
    const response = await fetch('http://127.0.0.1:3000/quadro?token=${FAKE_TOKEN}', {
      headers: ${JSON.stringify(headers)},
    });
    console.log(response.status);`;
  return Number(await outputOf(clientOf(container, script)));
}

function linesOf(log) {
  return log
    .split('\n')
    .filter((line) => line.startsWith('{'))
    .map((line) => JSON.parse(line));
}

function errorLinesOf(log) {
  return linesOf(log).filter((line) => line.level === 'error');
}

async function firstScriptOf(container) {
  const { body } = await request(container, '/entrar');
  return body.match(/\/_next\/static\/[^"?]+\.js/)[0];
}

/** Os estáticos que o script de cópia deixou na pasta que as versões dividem na tarefa. */
async function copiedFiles(copier) {
  const script = `
    import { readdirSync } from 'node:fs';
    console.log(JSON.stringify(readdirSync('/assets', { recursive: true })));`;
  const files = await docker(
    'run',
    ...HARDENED,
    `--volumes-from=${copier}`,
    IMAGE,
    '--input-type=module',
    '--eval',
    script,
  );
  return JSON.parse(files);
}

describe('imagem do painel', () => {
  it('sobe com usuário sem privilégio, disco só de leitura e sem repositório montado', async () => {
    const container = await startPanel();

    const [user, mounts] = await Promise.all([
      docker('inspect', '--format={{.Config.User}}', container),
      docker(
        'inspect',
        '--format={{range .Mounts}}{{.Type}}:{{.Destination}}{{end}}',
        container,
      ),
    ]);

    assert.equal(user, `${NONROOT_UID}:${NONROOT_UID}`);
    assert.equal(mounts, 'volume:/assets');
  });

  it('responde em /health sem sessão e sem deixar a resposta em cache', async () => {
    const container = await startPanel();

    const health = await request(container, '/health');

    assert.equal(health.status, 200);
    assert.deepEqual(JSON.parse(health.body), { status: 'ok' });
    assert.equal(health.headers['cache-control'], 'no-store');
  });

  it('responde à saúde do balanceador só no caminho com o nome do painel', async () => {
    const container = await startPanel();

    const [own, other] = [
      await request(container, '/health/backoffice'),
      await request(container, '/health/backoffice-bff'),
    ];

    assert.equal(own.status, 200);
    assert.notEqual(other.status, 200);
  });

  it('diz nas telas qual versão as montou, a mesma da imagem', async () => {
    const container = await startPanel();

    const { body } = await request(container, '/entrar');

    const page = new JSDOM(body).window.document.documentElement;
    assert.equal(page.getAttribute('data-dpl-id'), VERSION);
  });

  it('registra cada pedido com a versão que atendeu, menos a saúde e os arquivos que existem', async () => {
    const container = await startPanel({ APP_VERSION: VERSION });
    const script = await firstScriptOf(container);

    await request(container, script);
    await request(container, '/_next/static/chunks/de-outra-versao.js');
    const { stdout } = await run('docker', ['logs', container]);

    const requests = linesOf(stdout)
      .filter((line) => line.message === 'Pedido atendido')
      .map(({ route, status, version }) => ({ route, status, version }));
    assert.deepEqual(requests, [
      { route: '/entrar', status: 200, version: VERSION },
      { route: '/_next/static', status: 404, version: VERSION },
    ]);
  });

  it('copia os próprios estáticos para a pasta que as versões dividem', async () => {
    const container = await startPanel();
    const script = await firstScriptOf(container);
    const copier = await docker(
      'create',
      ...HARDENED.filter((option) => option !== '--rm'),
      IMAGE,
      'apps/frontend/backoffice/scripts/copy-static.mjs',
    );

    try {
      const log = await docker('start', '--attach', copier);
      const files = await copiedFiles(copier);

      assert.ok(files.includes(script.replace('/_next/static/', '')));
      assert.ok(JSON.parse(log).files > 0);
    } finally {
      await docker('rm', '--volumes', copier);
    }
  });

  it('manda para a página de entrar quem chega sem sessão', async () => {
    const container = await startPanel();

    const home = await request(container, '/quadro');

    assert.equal(home.status, 307);
    assert.equal(home.headers.location, '/entrar?returnTo=%2Fquadro');
  });

  it('atrás do balanceador, o endereço de entrar não leva o do container nem o de um cabeçalho forjado', async () => {
    const container = await startPanel();

    const home = await request(container, '/quadro', {
      host: 'painel.exemplo.com',
      'x-forwarded-proto': 'https',
      'x-forwarded-host': 'outro.exemplo.net',
    });

    assert.equal(home.headers.location, '/entrar?returnTo=%2Fquadro');
  });

  it('entrega os estáticos do build e o favicon', async () => {
    const container = await startPanel();
    const { body } = await request(container, '/entrar');
    const [script] = body.match(/\/_next\/static\/[^"]+\.js/);

    const [asset, icon] = [
      await request(container, script),
      await request(container, '/favicon.ico'),
    ];

    assert.equal(asset.status, 200);
    assert.match(asset.headers['cache-control'], /immutable/);
    assert.equal(icon.status, 200);
  });

  it('manda os cabeçalhos de segurança nas telas, nos estáticos e no redirecionamento', async () => {
    const container = await startPanel();
    const screen = await request(container, '/entrar');
    const [script] = screen.body.match(/\/_next\/static\/[^"]+\.js/);

    const responses = [
      screen,
      await request(container, script),
      await request(container, '/favicon.ico'),
      await request(container, '/quadro'),
    ];

    for (const { headers } of responses) {
      const missing = SECURITY_HEADERS.filter((name) => !headers[name]);
      assert.deepEqual(missing, []);
      assert.ok(headers[HTTPS_ONLY_HEADER]);
    }
  });

  it('não exige HTTPS do localhost, que outros serviços da máquina usam sem ele', async () => {
    const container = await startPanel();

    const { headers } = await request(container, '/entrar', {
      host: 'localhost:3000',
    });

    const missing = SECURITY_HEADERS.filter((name) => !headers[name]);
    assert.deepEqual(missing, []);
    assert.equal(headers[HTTPS_ONLY_HEADER], undefined);
  });

  it('registra uma vez, em JSON e sem o token, o pedido que o servidor não atendeu', async () => {
    const container = await startPanel();

    const status = await provokeServerError(container, 'req-provocado');
    await sleep(LOG_SETTLE_MS);
    const { stdout, stderr } = await run('docker', ['logs', container]);

    assert.equal(status, 500);
    const [line, ...repeated] = errorLinesOf(stdout);
    assert.deepEqual(repeated, []);
    assert.equal(line.requestId, 'req-provocado');
    assert.equal(line.route, '/quadro');
    assert.ok(!`${stdout}${stderr}`.includes(FAKE_TOKEN));
  });

  it('mostra o ambiente de cada container, com a mesma imagem', async () => {
    const homolog = await startPanel({
      APP_NAME: 'Painel <A> & B',
      APP_STAGE: 'homolog',
    });
    const production = await startPanel({ APP_STAGE: 'prod' });

    assert.match(await footerOf(homolog), /Painel <A> & B/);
    assert.match(await footerOf(homolog), /ambiente homolog/);
    assert.match(await footerOf(production), /ambiente prod/);
  });

  it('não sobe com o ambiente inválido, e diz o motivo no log', async () => {
    const container = await docker(
      'create',
      ...HARDENED,
      ...environmentArgs({ APP_STAGE: 'producao' }),
      IMAGE,
    );
    running.add(container);

    const start = run('docker', ['start', '--attach', container], {
      timeout: START_LIMIT_MS,
    });

    await assert.rejects(start, (failure) => {
      assert.equal(failure.code, 1);
      assert.match(failure.stdout, /"level":"error"/);
      assert.match(failure.stdout, /APP_STAGE inválido: \\"producao\\"/);
      return true;
    });
  });

  it('não traz arquivo de ambiente nem código-fonte, e dos scripts só o que copia os estáticos', async () => {
    const files = JSON.parse(
      await docker(
        'run',
        ...HARDENED,
        IMAGE,
        '--eval',
        "console.log(JSON.stringify(require('node:fs').readdirSync('/app', { recursive: true })))",
      ),
    );

    const unwanted = files.filter(
      (file) =>
        /(^|\/)\.env/.test(file) ||
        /^apps\/frontend\/backoffice\/src(\/|$)/.test(file),
    );
    const scripts = files.filter((file) =>
      file.startsWith('apps/frontend/backoffice/scripts/'),
    );

    assert.deepEqual(unwanted, []);
    assert.deepEqual(scripts, [
      'apps/frontend/backoffice/scripts/copy-static.mjs',
    ]);
  });

  it('no SIGTERM, termina os pedidos em andamento antes de sair', async () => {
    const container = await startPanel();
    const exitCode = docker('wait', container);
    const client = openRequests(container);
    const answered = outputOf(client);
    await new Promise((resolve) => client.stdout.once('data', resolve));

    await docker('kill', '--signal=SIGTERM', container);
    client.stdin.end('termine');

    const [started, ...results] = (await answered).trim().split('\n');
    assert.equal(started, 'em andamento');
    assert.deepEqual(results, Array(OPEN_REQUESTS).fill('completo'));
    assert.equal(await exitCode, String(SIGTERM_EXIT_CODE));
  });
});
