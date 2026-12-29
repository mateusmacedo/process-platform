/**
 * Publica no bucket os arquivos estáticos de uma versão do painel, em dois passos em volta da troca de versão.
 *
 * - `send <versão>`, antes da troca: envia o que falta, para a versão nova já nascer com os arquivos dela na borda.
 * - `retire <versão>`, depois da troca: aposenta o que não é da versão no ar. O prazo começa a contar aí.
 *
 * WHY: os arquivos saem da imagem publicada, e não da pasta de build, para o bucket ter exatamente os da versão pedida,
 * inclusive numa volta à anterior. Repetir qualquer um dos passos não muda nada.
 */
import { execFile } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdir, mkdtempDisposable, readdir, readFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join, relative } from 'node:path';
import { promisify } from 'node:util';
import {
  filesToSend,
  isImmutable,
  objectsToRetire,
  RETIRED_STORAGE_CLASS,
} from './static-release.mjs';

const run = promisify(execFile);

const REGION = 'us-east-1';
const CONTRACT = `/process-platform/local/${REGION}`;
const PANEL_FOLDER = '/app/apps/frontend/backoffice';
const RETIRED_TAG = 'retired=true';
const LONG_CACHE = 'public, max-age=31536000, immutable';
const SHORT_CACHE = 'public, max-age=300';
const COMMAND_LIMIT_MS = 120_000;
const COPIES_AT_ONCE = 4;
const LISTING_LIMIT_BYTES = 64 * 1024 * 1024;

/** WHY: o roteiro só fala com o Floci. Credencial real do ambiente nunca segue para o endpoint. */
function flociEnvironment() {
  const endpoint = process.env.AWS_ENDPOINT_URL ?? 'http://localhost:4566';
  const { hostname, protocol } = new URL(endpoint);
  if (protocol !== 'http:' || !['localhost', '127.0.0.1'].includes(hostname)) {
    throw new Error(`O endpoint ${endpoint} não é o Floci local.`);
  }
  const { AWS_PROFILE, AWS_SESSION_TOKEN, ...environment } = process.env;
  return {
    ...environment,
    AWS_ENDPOINT_URL: endpoint,
    AWS_ACCESS_KEY_ID: 'test',
    AWS_SECRET_ACCESS_KEY: 'test',
    AWS_REGION: REGION,
    AWS_PAGER: '',
  };
}

async function command(program, args) {
  const { stdout } = await run(program, args, {
    env: flociEnvironment(),
    timeout: COMMAND_LIMIT_MS,
    maxBuffer: LISTING_LIMIT_BYTES,
  });
  return stdout.trim();
}

const aws = (...args) => command('aws', [...args, '--output', 'json']);

async function awsJson(...args) {
  const output = await aws(...args);
  return output === '' ? {} : JSON.parse(output);
}

async function readContract(...names) {
  const { Parameters } = await awsJson(
    'ssm',
    'get-parameters',
    '--names',
    ...names.map((name) => `${CONTRACT}/${name}`),
  );
  const values = new Map(Parameters.map(({ Name, Value }) => [Name, Value]));
  return names.map((name) => values.get(`${CONTRACT}/${name}`));
}

/** NOTE: o container é só criado, para o Docker copiar os arquivos de dentro da imagem; ele nunca roda. */
async function extractFiles(image, folder) {
  const container = await command('docker', ['create', image]);
  try {
    await mkdir(join(folder, '_next'));
    await command('docker', [
      'cp',
      `${container}:${PANEL_FOLDER}/.next/static`,
      join(folder, '_next', 'static'),
    ]);
    await command('docker', [
      'cp',
      `${container}:${PANEL_FOLDER}/public/.`,
      folder,
    ]);
  } finally {
    await command('docker', ['rm', container]);
  }
}

async function describeFile(folder, path) {
  const content = await readFile(path);
  return {
    key: relative(folder, path),
    path,
    size: content.length,
    sha256: createHash('sha256').update(content).digest('hex'),
  };
}

/** NOTE: o arquivo ou a pasta com ponto na frente (`.gitkeep`) é do repositório, e não do navegador. */
const isForTheBrowser = ({ key }) =>
  !key.split('/').some((segment) => segment.startsWith('.'));

/** WHY: sem arquivo nenhum em `_next/static`, a imagem não é a do painel, e seguir aposentaria a versão no ar inteira. */
async function listFiles(folder) {
  const entries = await readdir(folder, {
    recursive: true,
    withFileTypes: true,
  });
  const paths = entries
    .filter((entry) => entry.isFile())
    .map((entry) => join(entry.parentPath, entry.name));
  const described = await Promise.all(
    paths.map((path) => describeFile(folder, path)),
  );
  const files = described.filter(isForTheBrowser);
  if (!files.some((file) => isImmutable(file.key))) {
    throw new Error('A imagem não tem arquivos em .next/static.');
  }
  return files;
}

async function sentSha256(bucket, key) {
  const { Metadata } = await awsJson(
    's3api',
    'head-object',
    '--bucket',
    bucket,
    '--key',
    key,
  );
  return Metadata?.sha256;
}

/** NOTE: só o arquivo de nome fixo é consultado um a um; nos outros o nome já diz o conteúdo. */
async function listObjects(bucket) {
  const { Contents = [] } = await awsJson(
    's3api',
    'list-objects-v2',
    '--bucket',
    bucket,
  );
  const objects = new Map();
  for (const { Key: key, Size: size, StorageClass: storageClass } of Contents) {
    const sha256 = isImmutable(key) ? undefined : await sentSha256(bucket, key);
    objects.set(key, { key, size, storageClass, sha256 });
  }
  return objects;
}

const urlPath = (key) => key.split('/').map(encodeURIComponent).join('/');

/** WHY: o `--include` é um padrão, e nome de rota do Next pode ter colchetes. */
const literalPattern = (key) => key.replaceAll(/[[?*]/g, '[$&]');

async function sendImmutable(bucket, folder, files) {
  if (files.length === 0) return;
  await aws(
    's3',
    'cp',
    folder,
    `s3://${bucket}`,
    '--recursive',
    '--only-show-errors',
    '--cache-control',
    LONG_CACHE,
    '--exclude',
    '*',
    ...files.flatMap(({ key }) => ['--include', literalPattern(key)]),
  );
}

async function sendMutable(bucket, { key, path, sha256 }) {
  await aws(
    's3',
    'cp',
    path,
    `s3://${bucket}/${key}`,
    '--only-show-errors',
    '--cache-control',
    SHORT_CACHE,
    '--metadata',
    `sha256=${sha256}`,
  );
}

/** NOTE: sem a borda no ar não há cache a limpar, e o parâmetro dela não existe. */
async function clearEdgeCache(files) {
  if (files.length === 0) return [];
  const [distribution] = await readContract('backoffice/edge-distribution/id');
  if (distribution === undefined) return [];
  const paths = files.map(({ key }) => `/${urlPath(key)}`);
  await aws(
    'cloudfront',
    'create-invalidation',
    '--distribution-id',
    distribution,
    '--paths',
    ...paths,
  );
  return paths;
}

function report(message, fields) {
  console.log(
    JSON.stringify({
      time: new Date().toISOString(),
      level: 'info',
      message,
      ...fields,
    }),
  );
}

/** WHY: a troca de versão só começa com a certeza de que o bucket tem todos os arquivos que a versão pede. */
async function confirmSent(bucket, files) {
  const missing = filesToSend(files, await listObjects(bucket));
  if (missing.length > 0) {
    throw new Error(
      `O bucket ficou sem ${missing.length} arquivos da versão; o primeiro é ${missing[0].key}.`,
    );
  }
}

async function send({ bucket, version, folder, files }) {
  const pending = filesToSend(files, await listObjects(bucket));
  const mutable = pending.filter((file) => !isImmutable(file.key));
  await sendImmutable(
    bucket,
    folder,
    pending.filter((file) => isImmutable(file.key)),
  );
  for (const file of mutable) await sendMutable(bucket, file);
  await confirmSent(bucket, files);

  report('Estáticos da versão enviados', {
    version,
    sent: pending.length,
    kept: files.length - pending.length,
    clearedFromEdge: await clearEdgeCache(mutable),
  });
}

/** WHY: copiar o objeto sobre ele mesmo recomeça a idade dele, e o prazo da expiração conta da saída do ar. */
async function retireObject(bucket, key) {
  await aws(
    's3api',
    'copy-object',
    '--bucket',
    bucket,
    '--copy-source',
    `${bucket}/${urlPath(key)}`,
    '--key',
    key,
    '--storage-class',
    RETIRED_STORAGE_CLASS,
    '--tagging-directive',
    'REPLACE',
    '--tagging',
    RETIRED_TAG,
  );
}

async function retire({ bucket, version, liveVersion, files }) {
  if (version !== liveVersion) {
    throw new Error(
      `A versão no ar é ${liveVersion}, e não ${version}; nada foi aposentado.`,
    );
  }
  const objects = await listObjects(bucket);
  const outdated = objectsToRetire(files, objects);
  for (let start = 0; start < outdated.length; start += COPIES_AT_ONCE) {
    await Promise.all(
      outdated
        .slice(start, start + COPIES_AT_ONCE)
        .map(({ key }) => retireObject(bucket, key)),
    );
  }

  report('Estáticos fora da versão aposentados', {
    version,
    retired: outdated.length,
    alreadyRetired: objects.size - files.length - outdated.length,
    kept: files.length,
  });
}

const steps = { send, retire };

async function main([step, version]) {
  if (!Object.hasOwn(steps, step ?? '') || !version) {
    throw new Error('uso: publish-static.mjs <send|retire> <versão>');
  }
  const [bucket, repository, liveVersion] = await readContract(
    'backoffice/static-bucket/name',
    'backoffice/ecr-repository/url',
    'backoffice/panel-release/image-tag',
  );
  if (bucket === undefined || repository === undefined) {
    throw new Error(
      'Falta o bucket ou o repositório do painel no SSM; aplique o infra-local-platform e o infra-local-data.',
    );
  }

  const folder = await mkdtempDisposable(join(tmpdir(), 'backoffice-static-'));
  try {
    await extractFiles(`${repository}:${version}`, folder.path);
    const files = await listFiles(folder.path);
    await steps[step]({
      bucket,
      version,
      liveVersion,
      folder: folder.path,
      files,
    });
  } finally {
    await folder.remove();
  }
}

await main(process.argv.slice(2));
