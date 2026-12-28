import { connection } from 'next/server';

/**
 * Diz ao orquestrador que o servidor do painel atende. Não chama o BFF: com ele fora do ar, reiniciar o painel não
 * resolveria nada.
 *
 * WHY: o `connection()` monta a resposta a cada pedido. Sem ele, o Next a gravaria no build e a serviria como arquivo
 * que pode ficar em cache por um ano.
 */
export async function GET(): Promise<Response> {
  await connection();
  return Response.json(
    { status: 'ok' },
    { headers: { 'Cache-Control': 'no-store' } },
  );
}
