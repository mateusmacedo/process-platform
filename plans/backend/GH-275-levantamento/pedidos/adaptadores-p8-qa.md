# Pedido P8: testes da ligação dos fornecedores (#277, qa)

Pasta de trabalho: a worktree `GH-276`. Leia inteiros: `regras-comuns.md`, `../desenho-adaptadores.md` (seções 4, 5, 6, 7 e 8), as entradas 106 e 113 a 116 do `GH-275-relatorio-de-decisoes.md` e a lib `packages/inference-langchain4j`.

## Arquivos exclusivos

`apps/backend/assistance/consumer/src/test/**`, `apps/backend/assistance/consumer/src/testFixtures/**` se precisar. Nenhum outro.

## Entregar (vermelho antes do código)

1. **Modo**: sem configuração, o serviço usa o determinístico; no modo `providers`, cada fornecedor vai ao adaptador dele; modo desconhecido, modelo vazio ou preço ausente impedem a partida, com mensagem sem segredo.
2. **Chaves** (`SecretsManagerProviderKeys`): lê uma vez e guarda por tempo limitado; a leitura simultânea é uma só; `invalidate` faz ler de novo; segredo ausente ou sem permissão vira chave indisponível, com um log `ERROR` só (fornecedor e classe da falha); a chave nunca aparece em log, `toString`, medida nem trace.
3. **Disjuntor** (`CircuitBreakingTurnInference`, SmallRye Fault Tolerance, um por fornecedor): abre com as falhas do desenho, recusa sem chamar o fornecedor, deixa passar um teste depois da espera e fecha; `LIMITED`, `REFUSED`, `TRUNCATED`, `OUT_OF_SHAPE` e cancelamento não contam como falha; a abertura de um fornecedor não afeta o outro; uma linha ao abrir e uma ao fechar; recusas em silêncio no log, contadas na medida `ProviderCircuitOpen`. Tempo controlado, sem espera real.
4. **Observabilidade** (`ObservedTurnInference`): `ProviderTurns`, `ProviderTurnMillis`, `ProviderTokens` e `ProviderCostMicros` com as dimensões do desenho; o `WARN` por volta que não completou; os atributos do trace; e marcador de conteúdo ausente em tudo.
5. **Biblioteca muda**: a categoria de log `dev.langchain4j` fica desligada na configuração do serviço.

Cada teste novo diz no retorno a falha esperada e a sabotagem que o derruba. Os casos de avaliação paga (seção 4) entram nas #280 e #281: não os escreva.

## Regras

- Não rode Gradle, `nx` nem `javac`: quem orquestra roda.
- Precisa de assinatura que não existe: declare no retorno a assinatura exata (pacote, nome, parâmetros) que o teste usa.
- Retorno em `../retornos/adaptadores-p8-qa.md`, gravado antes de encerrar.
