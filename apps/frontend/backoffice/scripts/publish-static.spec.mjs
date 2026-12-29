// @vitest-environment node

import { execFile } from 'node:child_process';
import { mkdir, stat, writeFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';

vi.mock('node:child_process', () => ({ execFile: vi.fn() }));

const CONTRACT = '/process-platform/local/us-east-1';
const REPOSITORY = 'ecr.local/painel';
const DISTRIBUTION = 'EDISTRIBUICAO';
const RETIRED = { storageClass: 'STANDARD_IA', tagging: 'retired=true' };
const OLD_CHUNK = '_next/static/chunks/velho.js';

/** O que a AWS e o Docker guardam, no lugar deles: o bucket, o contrato no SSM e os arquivos de cada imagem. */
let world;

const option = (args, name) => args[args.indexOf(name) + 1];

const valuesAfter = (args, name) => {
  const values = args.slice(args.indexOf(name) + 1);
  const end = values.findIndex((value) => value.startsWith('--'));
  return values.slice(0, end);
};

async function writeFiles(folder, files) {
  for (const [name, content] of Object.entries(files)) {
    await mkdir(dirname(join(folder, name)), { recursive: true });
    await writeFile(join(folder, name), content);
  }
}

const docker = {
  create: ([image]) => image,
  rm: ([container]) => {
    world.removedContainers.push(container);
    return container;
  },
  cp: async ([source, target]) => {
    if (world.copyFails) throw new Error('imagem ilegível');
    const image = world.images[source.slice(0, source.lastIndexOf(':'))];
    const isPublic = source.endsWith('/public/.');
    await writeFiles(target, isPublic ? image.public : image.static);
    return '';
  },
};

const sizeOf = async (path) => (await stat(path)).size;

async function sendFolder(args) {
  const included = args
    .filter((_, index) => args[index - 1] === '--include')
    .map((pattern) => pattern.replaceAll(/\[(.)\]/g, '$1'));
  for (const key of included.filter((name) => name !== world.lostUpload)) {
    world.bucket.set(key, {
      cacheControl: option(args, '--cache-control'),
      size: await sizeOf(join(args[2], key)),
    });
  }
}

async function sendFile(args) {
  world.bucket.set(args[3].replace('s3://estaticos/', ''), {
    cacheControl: option(args, '--cache-control'),
    size: await sizeOf(args[2]),
    sha256: option(args, '--metadata').replace('sha256=', ''),
  });
}

const aws = {
  'ssm get-parameters': (args) => ({
    Parameters: valuesAfter(args, '--names')
      .filter((name) => world.contract[name] !== undefined)
      .map((name) => ({ Name: name, Value: world.contract[name] })),
  }),
  's3api list-objects-v2': () =>
    world.bucket.size === 0
      ? undefined
      : {
          Contents: [...world.bucket].map(([key, object]) => ({
            Key: key,
            Size: object.size,
            StorageClass: object.storageClass ?? 'STANDARD',
          })),
        },
  's3api head-object': (args) => {
    const { sha256 } = world.bucket.get(option(args, '--key'));
    return sha256 === undefined ? {} : { Metadata: { sha256 } };
  },
  's3api copy-object': (args) => {
    const key = option(args, '--key');
    world.bucket.set(key, {
      ...world.bucket.get(key),
      storageClass: option(args, '--storage-class'),
      tagging: option(args, '--tagging'),
    });
  },
  's3 cp': (args) =>
    args.includes('--recursive') ? sendFolder(args) : sendFile(args),
  'cloudfront create-invalidation': (args) => {
    world.cleared.push(...valuesAfter(args, '--paths'));
  },
};

async function answer(program, args) {
  if (program === 'docker') return docker[args[0]](args.slice(1));
  const result = await aws[`${args[0]} ${args[1]}`](args);
  return result === undefined ? '' : JSON.stringify(result);
}

async function publish(...args) {
  vi.resetModules();
  process.argv = ['node', 'publish-static.mjs', ...args];
  await import('./publish-static.mjs');
  return JSON.parse(vi.mocked(console.log).mock.lastCall[0]);
}

const goLive = (version) => {
  world.contract[`${CONTRACT}/backoffice/panel-release/image-tag`] = version;
};

describe('publicação dos estáticos do painel', () => {
  const originalArgv = process.argv;

  beforeEach(() => {
    vi.spyOn(console, 'log').mockImplementation(() => undefined);
    vi.stubEnv('AWS_ENDPOINT_URL', undefined);
    world = {
      bucket: new Map(),
      cleared: [],
      removedContainers: [],
      contract: {
        [`${CONTRACT}/backoffice/static-bucket/name`]: 'estaticos',
        [`${CONTRACT}/backoffice/ecr-repository/url`]: REPOSITORY,
        [`${CONTRACT}/backoffice/edge-distribution/id`]: DISTRIBUTION,
      },
      images: {
        [`${REPOSITORY}:v1`]: {
          static: { 'chunks/velho.js': '1', 'chunks/[id].js': '2' },
          public: {
            'favicon.ico': 'azul',
            '.gitkeep': '',
            '.rascunho/nota.txt': 'interna',
          },
        },
        [`${REPOSITORY}:v2`]: {
          static: { 'chunks/novo.js': '3', 'chunks/[id].js': '2' },
          public: { 'favicon.ico': 'verde' },
        },
        [`${REPOSITORY}:vazia`]: {
          static: {},
          public: { 'favicon.ico': 'azul' },
        },
      },
    };
    vi.mocked(execFile).mockImplementation((program, args, _options, done) => {
      answer(program, args).then(
        (stdout) => done(null, { stdout }),
        (error) => done(error),
      );
    });
  });

  afterEach(() => {
    process.argv = originalArgv;
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
  });

  it('envia os arquivos da versão, com cache longo só nos de nome com hash', async () => {
    const report = await publish('send', 'v1');

    expect(Object.fromEntries(world.bucket)).toEqual({
      [OLD_CHUNK]: {
        cacheControl: 'public, max-age=31536000, immutable',
        size: 1,
      },
      '_next/static/chunks/[id].js': {
        cacheControl: 'public, max-age=31536000, immutable',
        size: 1,
      },
      'favicon.ico': {
        cacheControl: 'public, max-age=300',
        size: 4,
        sha256: expect.stringMatching(/^[0-9a-f]{64}$/),
      },
    });
    expect(report).toEqual({
      time: expect.any(String),
      level: 'info',
      message: 'Estáticos da versão enviados',
      version: 'v1',
      sent: 3,
      kept: 0,
      clearedFromEdge: ['/favicon.ico'],
    });
  });

  it('não muda nada ao repetir a publicação', async () => {
    goLive('v1');
    await publish('send', 'v1');
    await publish('retire', 'v1');
    const before = new Map(world.bucket);
    world.cleared = [];

    expect(await publish('send', 'v1')).toMatchObject({ sent: 0, kept: 3 });
    expect(await publish('retire', 'v1')).toMatchObject({ retired: 0 });

    expect(world.bucket).toEqual(before);
    expect(world.cleared).toEqual([]);
  });

  it('envia a versão nova sem aposentar a que ainda está no ar', async () => {
    await publish('send', 'v1');

    expect(await publish('send', 'v2')).toMatchObject({ sent: 2, kept: 1 });

    expect(world.bucket.get(OLD_CHUNK).storageClass).toBeUndefined();
  });

  it('aposenta com a etiqueta do prazo o que saiu do ar, e só uma vez', async () => {
    await publish('send', 'v1');
    await publish('send', 'v2');
    goLive('v2');

    expect(await publish('retire', 'v2')).toMatchObject({
      message: 'Estáticos fora da versão aposentados',
      retired: 1,
      alreadyRetired: 0,
      kept: 3,
    });
    expect(world.bucket.get(OLD_CHUNK)).toMatchObject(RETIRED);
    expect(await publish('retire', 'v2')).toMatchObject({
      retired: 0,
      alreadyRetired: 1,
    });
  });

  it('traz de volta os arquivos aposentados ao voltar à versão anterior', async () => {
    await publish('send', 'v1');
    await publish('send', 'v2');
    goLive('v2');
    await publish('retire', 'v2');

    expect(await publish('send', 'v1')).toMatchObject({ sent: 2, kept: 1 });

    expect(world.bucket.get(OLD_CHUNK)).not.toMatchObject(RETIRED);
  });

  it('não limpa o cache quando a borda não está no ar', async () => {
    delete world.contract[`${CONTRACT}/backoffice/edge-distribution/id`];

    expect(await publish('send', 'v1')).toMatchObject({ clearedFromEdge: [] });

    expect(world.cleared).toEqual([]);
  });

  it('interrompe a publicação quando um arquivo não chega ao bucket', async () => {
    world.lostUpload = OLD_CHUNK;

    await expect(publish('send', 'v1')).rejects.toThrow(
      `O bucket ficou sem 1 arquivos da versão; o primeiro é ${OLD_CHUNK}.`,
    );
  });

  it('não aposenta nada em nome de uma versão que não está no ar', async () => {
    await publish('send', 'v1');
    goLive('v1');

    await expect(publish('retire', 'v2')).rejects.toThrow(
      'A versão no ar é v1, e não v2; nada foi aposentado.',
    );

    expect(world.bucket.get(OLD_CHUNK).storageClass).toBeUndefined();
  });

  it('não aposenta nada quando a imagem não tem os arquivos do painel', async () => {
    await publish('send', 'v1');
    goLive('vazia');

    await expect(publish('retire', 'vazia')).rejects.toThrow(
      'A imagem não tem arquivos em .next/static.',
    );

    expect(world.bucket.get(OLD_CHUNK).storageClass).toBeUndefined();
  });

  it('remove o container da cópia também quando a cópia falha', async () => {
    world.copyFails = true;

    await expect(publish('send', 'v1')).rejects.toThrow('imagem ilegível');

    expect(world.removedContainers).toEqual([`${REPOSITORY}:v1`]);
  });

  it('nunca leva credencial real ao endpoint', async () => {
    vi.stubEnv('AWS_PROFILE', 'conta-real');
    vi.stubEnv('AWS_ACCESS_KEY_ID', 'chave-real');

    await publish('send', 'v1');

    for (const [, , { env }] of vi.mocked(execFile).mock.calls) {
      expect(env).toMatchObject({
        AWS_ENDPOINT_URL: 'http://localhost:4566',
        AWS_ACCESS_KEY_ID: 'test',
      });
      expect(env).not.toHaveProperty('AWS_PROFILE');
    }
  });

  it('recusa um endpoint que não é o Floci, sem chamar nada', async () => {
    vi.stubEnv('AWS_ENDPOINT_URL', 'https://s3.us-east-1.amazonaws.com');

    await expect(publish('send', 'v1')).rejects.toThrow('não é o Floci local');

    expect(execFile).not.toHaveBeenCalled();
  });

  it('diz o que falta aplicar quando o bucket não está no contrato', async () => {
    delete world.contract[`${CONTRACT}/backoffice/static-bucket/name`];

    await expect(publish('send', 'v1')).rejects.toThrow(
      'Falta o bucket ou o repositório do painel no SSM',
    );
  });

  it.each([[[]], [['apagar', 'v1']], [['send']]])(
    'recusa o uso errado: %j',
    async (args) => {
      await expect(publish(...args)).rejects.toThrow(
        'uso: publish-static.mjs <send|retire> <versão>',
      );
    },
  );
});
