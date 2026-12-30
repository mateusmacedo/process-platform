# Retorno do arquiteto: desenho dos adaptadores (#277), 30/12/2026

## Arquivos

- `plans/backend/GH-275-levantamento/desenho-adaptadores.md` (novo): o desenho, com as 8 seções do pedido.
- Este retorno. Nenhum código, commit, subagente, Gradle, `nx`, container ou chamada paga.

## Achados que mudam o plano

1. `claude-sonnet-5-6` não deixa desligar o raciocínio, e os dois fornecedores pedem o raciocínio de volta junto do resultado das ferramentas. A porta precisa de um estado opaco em `PastTurn` e `TurnEnded`.
2. Só o `langchain4j` 1.26.0 (publicado em 30/12/2026) devolve os blocos da Anthropic como vieram e cancela antes da resposta. O `quarkus-bom` não gerencia a biblioteca.
3. A 1.26.0 pede Jackson 2.23.1 e `mutiny-zero` 1.3.1; o `enforcedPlatform` (`assistance/consumer/build.gradle:10-13`) força 2.21.8 e 1.2.1. Compatibilidade não conferida.
4. A extensão do Quarkus 1.13.4 troca o cliente da biblioteca: ficam os módulos puros.
5. `retry-after` não chega em nenhuma versão; a recusa só se lê nos eventos crus da biblioteca; a OpenAI só devolve o primeiro item de raciocínio.
6. Os segredos e os parâmetros SSM das chaves já existem no Terraform; faltam a permissão e as variáveis do consumidor.
7. Anthropic: "may not train models on Customer Content from Services" (Commercial Terms, 17/06/2025). As duas páginas oficiais de retenção dizem coisas diferentes; o desenho cita as duas.
8. O desenho da base (4.8) deixou o circuit breaker para esta parte: proposto o SmallRye Fault Tolerance do BOM, que pede aval.

## Decisões

As 15 estão na seção 8 do desenho (A1 a A15), com opções, escolhida, porquê e fonte. Precisam entrar no `GH-275-relatorio-de-decisoes.md`, que não editei (o pedido limita a escrita ao desenho e ao retorno).

## Questões para o mantenedor

1. `langchain4j` 1.26.0 (recomendada) ou 1.19.3.
2. Ler a recusa nos eventos crus da biblioteca (recomendado: sim).
3. Circuit breaker com `quarkus-smallrye-fault-tolerance` (recomendado) ou sem disjuntor.
4. Casos das partes 5 e 6 entram com as intenções delas (recomendado).
5. Retenção padrão no piloto (recomendado) ou ZDR antes.

## Não conferido

Compilação e build nativo; Jackson e `mutiny-zero`; se o `timeout` do JDK cobre o corpo do fluxo; enum com texto vazio em modo estrito; `temperature` recusada no `claude-sonnet-5-6` (a documentação lida a recusa no 5.5; o desenho não a envia); o padrão 0.7 da extensão; os eventos crus no `Publisher` da OpenAI; histórico sem raciocínio na OpenAI; o formato SSE real (rodada K2).

## Observação sobre o processo

O `regras-comuns.md` citado nas duas pastas fala da GH-313 e da worktree GH-322. Segui o pedido e a mensagem do líder (worktree GH-276); usei só as regras gerais dele.

## Depende de outro papel

Os passos P0 a P11 e K1 a K5 da seção 7, com as listas exclusivas de arquivos. A questão 1 segura só o P2, o P5 ao P7 e o P10; o P1, o P3 e o P4 podem começar (depois do P0, o registro das decisões).
