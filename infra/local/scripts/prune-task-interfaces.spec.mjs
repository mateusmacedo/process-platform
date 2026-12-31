import { spawnSync } from 'node:child_process';
import {
  chmodSync,
  mkdirSync,
  mkdtempSync,
  readdirSync,
  readFileSync,
  statSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { delimiter, join } from 'node:path';

import { describe, expect, it, vi } from 'vitest';

import {
  dockerRunner,
  dockerStore,
  main,
  pruneTaskInterfaces,
  STORE_FILE,
} from './prune-task-interfaces.mjs';

const VOLUME = 'process-platform-infra-local_floci-data';
const TASK_ARN =
  'arn:aws:ecs:us-east-1:000000000000:task/process-platform-local/';
const NOW = () => new Date('2026-12-31T12:00:00.000Z');
const STAMP = '2026-12-31T12-00-00-000Z';

const networkInterface = (id, overrides = {}) => ({
  networkInterfaceId: `eni-${id}`,
  subnetId: 'subnet-a',
  description: `ECS task ${TASK_ARN}${id}`,
  privateIpAddress: `10.20.0.${id}`,
  attachment: null,
  ...overrides,
});

const manyTaskInterfaces = (count, subnetId) =>
  Array.from({ length: count }, (_, index) =>
    networkInterface(`${subnetId}-${index}`, { subnetId }),
  );

const keyOf = (record) =>
  `000000000000/us-east-1::${record.networkInterfaceId}`;

const storeFile = (...records) =>
  JSON.stringify(
    Object.fromEntries(records.map((record) => [keyOf(record), record])),
  );

const database = networkInterface(9, { description: 'RDSNetworkInterface' });

function fakeStore({
  content = null,
  inUse = false,
  mode = 'persistent',
} = {}) {
  return {
    storageMode: vi.fn(() => mode),
    isInUse: vi.fn(() => inUse),
    read: vi.fn(() => content),
    replace: vi.fn(() => ({
      copy: 'backups/copy.json',
      record: 'backups/copy.removed.json',
    })),
  };
}

function prune(store) {
  const log = vi.fn();
  const warn = vi.fn();
  const result = pruneTaskInterfaces({ store, now: NOW, log, warn });
  const text = (spy) => spy.mock.calls.flat().join('\n');
  return { result, log: text(log), warn: text(warn) };
}

const writtenKeys = (store) =>
  Object.keys(JSON.parse(store.replace.mock.calls[0][0].content));

describe('pruneTaskInterfaces', () => {
  it('tira só as interfaces de tarefa do ECS com o volume sem uso', () => {
    const store = fakeStore({
      content: storeFile(networkInterface(4), networkInterface(5), database),
    });

    const { result, log } = prune(store);

    expect(result).toBe('pruned');
    expect(writtenKeys(store)).toEqual([keyOf(database)]);
    const [{ stamp, record }] = store.replace.mock.calls[0];
    expect(stamp).toBe(STAMP);
    expect(JSON.parse(record).removed).toEqual([
      {
        key: keyOf(networkInterface(4)),
        id: 'eni-4',
        ip: '10.20.0.4',
        subnetId: 'subnet-a',
        task: `${TASK_ARN}4`,
      },
      expect.objectContaining({ id: 'eni-5' }),
    ]);
    expect(log).toContain('2 interfaces');
    expect(log).toContain('subnet-a: 2');
    expect(log).toContain('backups/copy.removed.json');
  });

  it('mantém a interface de tarefa que tem attachment', () => {
    const attached = networkInterface(6, {
      attachment: { status: 'attached' },
    });
    const store = fakeStore({
      content: storeFile(attached, networkInterface(7)),
    });

    prune(store);

    expect(writtenKeys(store)).toEqual([keyOf(attached)]);
  });

  it('não grava com o volume em uso e avisa a sub-rede perto do limite', () => {
    const store = fakeStore({
      content: storeFile(...manyTaskInterfaces(200, 'subnet-a'), database),
      inUse: true,
    });

    const { result, warn } = prune(store);

    expect(result).toBe('in-use');
    expect(store.replace).not.toHaveBeenCalled();
    expect(warn).toContain('subnet-a: 201 de 251');
    expect(warn).toContain('pnpm nx down infra-local');
    expect(warn).toContain('pnpm nx up infra-local');
    expect(warn).not.toContain('órfã');
  });

  it('conta por sub-rede, e não pela soma das duas', () => {
    const store = fakeStore({
      content: storeFile(
        ...manyTaskInterfaces(150, 'subnet-a'),
        ...manyTaskInterfaces(150, 'subnet-b'),
      ),
      inUse: true,
    });

    const { result, log, warn } = prune(store);

    expect(result).toBe('in-use');
    expect(log).toContain('subnet-a: 150 de 251');
    expect(log).toContain('subnet-b: 150 de 251');
    expect(warn).toBe('');
  });

  it.each([
    ['uma lista', '[]'],
    ['um texto que não é JSON', '{"truncado'],
    ['um número', '3'],
    ['um valor nulo', '{"chave":null}'],
    ['um valor sem networkInterfaceId', '{"chave":{"subnetId":"subnet-a"}}'],
  ])('não grava diante de formato desconhecido: %s', (_, content) => {
    const store = fakeStore({ content });

    const { result, warn } = prune(store);

    expect(result).toBe('unreadable');
    expect(store.replace).not.toHaveBeenCalled();
    expect(warn).toContain('formato desconhecido');
  });

  it.each([
    ['sem arquivo', null, 'absent'],
    ['sem interface de tarefa', storeFile(database), 'clean'],
  ])('não grava %s', (_, content, expected) => {
    const store = fakeStore({ content });

    const { result, log } = prune(store);

    expect(result).toBe(expected);
    expect(store.replace).not.toHaveBeenCalled();
    expect(log).not.toBe('');
  });

  it.each(['hybrid', 'wal'])('avisa e não age no armazenamento %s', (mode) => {
    const store = fakeStore({ mode });

    const { result, warn } = prune(store);

    expect(result).toBe('unsupported-mode');
    expect(warn).toContain(mode);
    expect(store.read).not.toHaveBeenCalled();
    expect(store.replace).not.toHaveBeenCalled();
  });

  it('confere o uso do volume antes de ler e outra vez antes de gravar', () => {
    const store = fakeStore({ content: storeFile(networkInterface(4)) });

    prune(store);

    const [firstCheck, lastCheck] = store.isInUse.mock.invocationCallOrder;
    const [read] = store.read.mock.invocationCallOrder;
    const [replace] = store.replace.mock.invocationCallOrder;
    expect(firstCheck).toBeLessThan(read);
    expect(read).toBeLessThan(lastCheck);
    expect(lastCheck).toBeLessThan(replace);
  });

  it('não grava quando o Floci sobe depois da leitura', () => {
    const store = fakeStore({ content: storeFile(networkInterface(4)) });
    store.isInUse.mockReturnValueOnce(false).mockReturnValueOnce(true);

    const { result, log } = prune(store);

    expect(result).toBe('in-use');
    expect(log).toContain('nada é gravado');
    expect(store.replace).not.toHaveBeenCalled();
  });

  it('entrega o conteúdo lido a quem troca o arquivo', () => {
    const content = storeFile(networkInterface(4));
    const store = fakeStore({ content });

    prune(store);

    expect(store.replace.mock.calls[0][0].original).toBe(content);
  });

  it('não faz nada com o armazenamento em memória', () => {
    const store = fakeStore({ mode: 'memory' });

    const { result, warn } = prune(store);

    expect(result).toBe('memory');
    expect(warn).toBe('');
    expect(store.read).not.toHaveBeenCalled();
  });

  it.each(['read', 'replace'])(
    'transforma a falha do Docker em %s num aviso',
    (step) => {
      const store = fakeStore({ content: storeFile(networkInterface(4)) });
      store[step].mockImplementation(() => {
        throw new Error('daemon fora do ar');
      });

      const { result, warn } = prune(store);

      expect(result).toBe('failed');
      expect(warn).toContain('daemon fora do ar');
    },
  );
});

function fakeDocker({
  volumes = [VOLUME],
  containers = '',
  mode = 'persistent',
  alter = (input) => input,
} = {}) {
  const calls = [];
  const config = {
    volumes: { 'floci-data': { name: VOLUME } },
    services: { floci: { environment: { FLOCI_STORAGE_MODE: mode } } },
  };
  const run = (args, { input = '' } = {}) => {
    calls.push(args);
    if (args[1] === 'config') return JSON.stringify(config);
    if (args[0] === 'volume') return `${volumes.join('\n')}\n`;
    if (args[0] === 'ps') return containers;
    const script = args.at(-1);
    const result = spawnSync('sh', ['-c', script], {
      input: alter(input, script),
      encoding: 'utf8',
    });
    if (result.status !== 0) throw new Error(result.stderr);
    return result.stdout;
  };
  const shellCalls = () => calls.filter((args) => args[1] === 'run');
  return { run, calls, shellCalls };
}

function dataDirWith(content) {
  const dir = mkdtempSync(join(tmpdir(), 'prune-task-interfaces-'));
  writeFileSync(join(dir, STORE_FILE), content);
  chmodSync(join(dir, STORE_FILE), 0o600);
  return dir;
}

const stored = (dir) => readFileSync(join(dir, STORE_FILE), 'utf8');
const copyName = `ec2-network-interfaces-${STAMP}.json`;
const recordName = `ec2-network-interfaces-${STAMP}.removed.json`;
const replacement = { content: '{}', stamp: STAMP, record: '{"removed":[1]}' };

const shellArgs = (dir) => [
  'compose',
  'run',
  '--rm',
  '--no-deps',
  '-T',
  '--volume',
  `${VOLUME}:${dir}`,
  'floci-bootstrap',
  expect.any(String),
];

describe('dockerStore', () => {
  it('procura só container em execução que monta o volume', () => {
    const docker = fakeDocker({ containers: 'abc123\n' });

    expect(dockerStore({ run: docker.run }).isInUse()).toBe(true);
    expect(docker.calls.at(-1)).toEqual([
      'ps',
      '-q',
      '--filter',
      `volume=${VOLUME}`,
    ]);
  });

  it('considera o volume sem uso quando nenhum container o monta', () => {
    const docker = fakeDocker();

    expect(dockerStore({ run: docker.run }).isInUse()).toBe(false);
  });

  it('lê o modo de armazenamento da configuração do compose', () => {
    const docker = fakeDocker({ mode: 'wal' });
    const store = dockerStore({ run: docker.run });

    expect(store.storageMode()).toBe('wal');
    store.isInUse();

    expect(docker.calls.filter((args) => args[1] === 'config')).toEqual([
      ['compose', 'config', '--format', 'json'],
    ]);
  });

  it('lê o arquivo por um container de uso único, sem subir o Floci', () => {
    const dir = dataDirWith('{"a":1}');
    const docker = fakeDocker();

    const content = dockerStore({ run: docker.run, dataDir: dir }).read();

    expect(content).toBe('{"a":1}');
    expect(docker.shellCalls()).toEqual([shellArgs(dir)]);
  });

  it('devolve nulo quando o volume não tem o arquivo', () => {
    const dir = mkdtempSync(join(tmpdir(), 'prune-task-interfaces-'));
    const docker = fakeDocker();

    expect(dockerStore({ run: docker.run, dataDir: dir }).read()).toBeNull();
  });

  it('não monta o volume que ainda não existe', () => {
    const docker = fakeDocker({ volumes: [`${VOLUME}-outro`] });

    expect(dockerStore({ run: docker.run }).read()).toBeNull();
    expect(docker.shellCalls()).toEqual([]);
  });

  it('guarda a cópia e o registro e troca o arquivo, mantendo o modo', () => {
    const dir = dataDirWith('{"antes":true}');
    const docker = fakeDocker();

    const paths = dockerStore({ run: docker.run, dataDir: dir }).replace({
      ...replacement,
      original: '{"antes":true}',
      content: '{"depois":"ação"}',
    });

    expect(stored(dir)).toBe('{"depois":"ação"}');
    expect(statSync(join(dir, STORE_FILE)).mode & 0o777).toBe(0o600);
    expect(readFileSync(join(dir, 'backups', copyName), 'utf8')).toBe(
      '{"antes":true}',
    );
    expect(readFileSync(join(dir, 'backups', recordName), 'utf8')).toBe(
      replacement.record,
    );
    expect(paths).toEqual({
      copy: `${VOLUME}:backups/${copyName}`,
      record: `${VOLUME}:backups/${recordName}`,
    });
    expect(docker.shellCalls()).toEqual([shellArgs(dir), shellArgs(dir)]);
  });

  it('não troca o arquivo que mudou depois da leitura', () => {
    const dir = dataDirWith('{"gravado":"pelo Floci"}');
    const docker = fakeDocker();
    const store = dockerStore({ run: docker.run, dataDir: dir });

    expect(() =>
      store.replace({ ...replacement, original: '{"antes":true}' }),
    ).toThrow();
    expect(stored(dir)).toBe('{"gravado":"pelo Floci"}');
    expect(readdirSync(dir)).toEqual([STORE_FILE]);
  });

  it('não troca o arquivo quando a cópia falha', () => {
    const dir = dataDirWith('{"antes":true}');
    mkdirSync(join(dir, 'backups', copyName, STORE_FILE), { recursive: true });
    const docker = fakeDocker();
    const store = dockerStore({ run: docker.run, dataDir: dir });

    expect(() =>
      store.replace({ ...replacement, original: '{"antes":true}' }),
    ).toThrow();
    expect(stored(dir)).toBe('{"antes":true}');
    expect(readdirSync(join(dir, 'backups'))).toEqual([copyName]);
    expect(docker.shellCalls()).toHaveLength(1);
  });

  it('não troca o arquivo quando o conteúdo chega truncado', () => {
    const dir = dataDirWith('{"antes":true}');
    const docker = fakeDocker({
      alter: (input, script) =>
        script.includes('.tmp') ? input.slice(0, 3) : input,
    });
    const store = dockerStore({ run: docker.run, dataDir: dir });

    expect(() =>
      store.replace({
        ...replacement,
        original: '{"antes":true}',
        content: '{"depois":true}',
      }),
    ).toThrow();
    expect(stored(dir)).toBe('{"antes":true}');
  });
});

describe('dockerRunner', () => {
  it('chama o docker na pasta do compose, com tempo limite', () => {
    const execute = vi.fn(() => 'saída');

    const output = dockerRunner(execute)(['ps', '-q'], { input: 'entrada' });

    expect(output).toBe('saída');
    expect(execute).toHaveBeenCalledWith('docker', ['ps', '-q'], {
      cwd: join(import.meta.dirname, '..'),
      input: 'entrada',
      encoding: 'utf8',
      stdio: 'pipe',
      timeout: 120_000,
      maxBuffer: 16 * 1024 * 1024,
    });
  });
});

describe('main', () => {
  it('limpa o volume pelo Docker', () => {
    const dir = dataDirWith(storeFile(networkInterface(4), database));
    const docker = fakeDocker();

    const result = main({
      run: docker.run,
      dataDir: dir,
      log: vi.fn(),
      warn: vi.fn(),
    });

    expect(result).toBe('pruned');
    expect(Object.keys(JSON.parse(stored(dir)))).toEqual([keyOf(database)]);
  });
});

describe('main com FLOCI_PRUNE_INTERFACES=false', () => {
  it('deixa o volume como está e diz que a limpeza foi pulada', () => {
    const docker = fakeDocker();
    const log = vi.fn();

    const result = main({
      run: docker.run,
      env: { FLOCI_PRUNE_INTERFACES: 'false' },
      log,
      warn: vi.fn(),
    });

    expect(result).toBe('skipped');
    expect(docker.calls).toEqual([]);
    expect(log.mock.calls.flat().join('')).toContain('FLOCI_PRUNE_INTERFACES');
  });
});

function fakeDockerBinary(exitCode) {
  const dir = mkdtempSync(join(tmpdir(), 'prune-task-interfaces-bin-'));
  const config = JSON.stringify({
    services: { floci: { environment: { FLOCI_STORAGE_MODE: 'memory' } } },
  });
  writeFileSync(
    join(dir, 'docker'),
    `#!/bin/sh\necho "$*" >> '${dir}/calls'\necho '${config}'\nexit ${exitCode}\n`,
  );
  chmodSync(join(dir, 'docker'), 0o755);
  return dir;
}

describe('node scripts/prune-task-interfaces.mjs', () => {
  it.each([
    ['o Docker responde', 0, 'armazenamento em memória'],
    ['o Docker falha', 1, 'a limpeza falhou'],
  ])('roda como no alvo up e sai com 0 quando %s', (_, exitCode, said) => {
    const bin = fakeDockerBinary(exitCode);

    const result = spawnSync(
      process.execPath,
      ['scripts/prune-task-interfaces.mjs'],
      {
        cwd: join(import.meta.dirname, '..'),
        env: { ...process.env, PATH: `${bin}${delimiter}${process.env.PATH}` },
        encoding: 'utf8',
      },
    );

    expect(result.status).toBe(0);
    expect(`${result.stdout}${result.stderr}`).toContain(said);
    expect(readFileSync(join(bin, 'calls'), 'utf8')).toBe(
      'compose config --format json\n',
    );
  });
});
