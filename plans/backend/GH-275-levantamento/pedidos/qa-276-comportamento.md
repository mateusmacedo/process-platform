# Pedido ao qa: o que o núcleo faz e ainda não tem teste (#276, passo 1.4.5)

Leia antes `regras.md` ou o arquivo de regras comuns desta pasta, `../retornos/backend-276-comportamento.md` inteiro, `../retornos/qa-276-nucleo.md` (as sabotagens) e as entradas 78 a 88 de `../../GH-275-relatorio-de-decisoes.md`.

## O que entregar

1. Testes de cada item da seção "O que o qa deve cobrir a mais" do retorno do backend. O código já existe: devem dar verde. Se um der vermelho, é defeito; diga qual e não mude o código.
2. A lista das sabotagens do núcleo, pronta para o programa de quem orquestra: arquivo, trecho exato (que ocorre uma vez só), a troca e o teste que deve cair. Uma por proteção: posse perdida, teto por pessoa e por espaço, parada, permissão retirada no meio, trecho sem origem, parte fora da seleção, ajuste único, numeração das reservas, conteúdo tratado como dado, contorno de aprovação só com pedido.
3. Uma leitura crítica: procure no núcleo uma decisão que nenhum teste prende, e escreva o teste.

## Limites, e por quê

- Só `src/test` e `src/testFixtures` de `packages/inference` e `apps/backend/assistance/core`.
- Gradle quem roda é quem orquestra.

Retorno: `../retornos/qa-276-comportamento.md`.
