// Termina o TLS do navegador de teste e entrega à distribuição do Floci em HTTP. Uso: node tls-terminator.mjs <porta>
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import http from 'node:http';
import https from 'node:https';
import { tmpdir } from 'node:os';

const state = `${process.env.TMPDIR ?? tmpdir()}/gh-259`;
const [id] = readFileSync(`${state}/dist`, 'utf8').toLowerCase().split('\t');
const host = `${id}.cloudfront.localhost.floci.io`;
const [key, cert] = [`${state}/key.pem`, `${state}/cert.pem`];
if (!existsSync(cert)) {
  execFileSync(
    'openssl',
    [
      'req',
      '-x509',
      '-newkey',
      'rsa:2048',
      '-nodes',
      '-days',
      '2',
      '-subj',
      `/CN=${host}`,
      '-addext',
      `subjectAltName=DNS:${host}`,
      '-keyout',
      key,
      '-out',
      cert,
    ],
    { stdio: 'ignore' },
  );
}
const agent = new http.Agent({ keepAlive: true });
https
  .createServer(
    { key: readFileSync(key), cert: readFileSync(cert) },
    (request, response) => {
      const upstream = http.request(
        {
          host: '127.0.0.1',
          port: 4566,
          agent,
          method: request.method,
          path: request.url,
          headers: { ...request.headers, 'x-forwarded-proto': 'https' },
        },
        (answer) => {
          response.writeHead(answer.statusCode, answer.headers);
          response.flushHeaders();
          answer.pipe(response);
        },
      );
      upstream.on('error', (error) => {
        console.log(
          new Date().toISOString(),
          request.method,
          request.url.split('?')[0],
          error.code,
        );
        if (!response.headersSent) response.writeHead(599);
        response.end();
      });
      response.on('close', () => upstream.destroy());
      request.pipe(upstream);
    },
  )
  .listen(Number(process.argv[2]), '127.0.0.1', () =>
    console.log(`https://${host}:${process.argv[2]}`),
  );
