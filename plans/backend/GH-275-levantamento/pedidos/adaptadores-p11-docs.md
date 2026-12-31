# Pedido P11: guia do fornecedor de inferência (#277, arquiteto)

Leia inteiros: `regras-comuns.md`, `../desenho-adaptadores.md`, os retornos `adaptadores-p5-*`, `p6-*`, `p7-*`, `p8-qa`, `p9-backend` e `p10-devops`, e o ADR 0065. Confira cada afirmação no código, e não no desenho.

## Arquivos exclusivos

`docs/guides/fornecedor-de-inferencia.md` (novo), a linha dele no `docs/README.md`, o ADR 0065 (só o trecho dos fornecedores) e `apps/backend/assistance/README.md`.

## Entregar

1. O guia, para quem opera: como ligar um fornecedor (gravar a chave no Secrets Manager à mão, fora de chat, arquivo, log e linha de comando; modelos, preços e modo no SSM; implantar), como conferir que ligou (a linha da partida, as medidas), o que cada estado da volta quer dizer e o que fazer, o que o disjuntor faz, como trocar a chave, como desligar em minutos (voltar o modo para `deterministic`) e o que não é guardado nem registrado.
2. O que ainda não foi provado, dito sem rodeio: nenhuma chamada paga foi feita, os corpos vêm da documentação, o build nativo e a saída de rede esperam a conferência final.
3. No ADR 0065: `langchain4j` 1.26.0 só no adaptador, disjuntor da SmallRye, limites e retenção (a do piloto com dado real é escolha do mantenedor).

Comando em exemplo segue a rule `floci-only` e nunca traz valor de segredo. Rode `node tools/ai/check-instructions.mjs`, `check-floci-only.mjs`, `check-legacy-name.mjs` e o Biome nos arquivos. Retorno em `../retornos/adaptadores-p11-docs.md`.
