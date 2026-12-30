# Pedido ao backend: achados do Sonar no código da operação assistida

Valem as `regras-comuns.md` desta pasta. Worktree `GH-276`. A lista está em `sonar-276-achados.md`: arquivo, linha, regra e mensagem dos 97 achados. As linhas são as do commit `e45bc1e77`; podem ter andado poucas linhas.

## Arquivos exclusivos

Só os arquivos citados na lista e os que a correção de assinatura obrigar (quem chama). Terraform, Go, contratos e documentos não são seus.

## O que entregar

1. Cada achado corrigido **na causa**. É proibido marcar, suprimir (`@SuppressWarnings`, `NOSONAR`) ou mudar a configuração do Sonar.
2. `S3077` em `StageTrail` baixa a nota de confiabilidade: diga no retorno qual corrida existe de fato e como a troca a fecha.
3. `S107`: agrupe parâmetros num tipo com nome do domínio; não crie um saco de argumentos.
4. `S2925`: espera por condição ou relógio controlado, sem dormir.
5. `S2699` e `S1186`: o teste prova algo que o nome dele diz.
6. `S1135`: é a palavra "todo" em português no comentário; reescreva a frase sem mudar o sentido.
7. `S8786`: a expressão nova aceita e recusa o mesmo que a antiga; cite o teste que prova.
8. Nenhum comportamento muda. O que mudar de propósito vai em destaque no retorno.

Java não se roda: escreva, diga que não rodou e liste o que rodar. Nos arquivos do painel e do e2e, pode rodar um arquivo do Vitest por vez, pelo `heavy-run`.

Retorno: `../retornos/sonar-276-backend.md`, com uma linha por achado (o que mudou), as decisões e o que não foi provado.
