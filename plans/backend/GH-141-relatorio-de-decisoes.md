# GH-141: relatório de decisões

Issue [#141](https://github.com/mateusmacedo/process-platform/issues/141). Plano: [GH-141-disco-do-loki.md](./GH-141-disco-do-loki.md).

## O que o mantenedor decidiu

- 22/12/2026: seguir até levar todas as issues do tema à `main`, pelos caminhos recomendados, com cada decisão registrada.
- 23/12/2026: verificar no fim, corrigindo tudo de uma vez.

## O que foi escolhido pelo caminho recomendado

### Tratar o defeito agora ou só relatar (23/12/2026, 16:31)

- **Opções**: 1) corrigir junto com o registro da conferência: o defeito é da pilha entregue na #126 e apareceu na conferência dela; perde: o PR deixa de ser só documentação; 2) relatar e deixar para depois: PR menor; perde: a pilha fica sem logs numa máquina com o disco cheio, sem aviso.
- **Escolhida**: 1, com issue própria.

### O limite (23/12/2026, 16:32)

- **Opções**: 1) 0, que desliga a proteção: nunca para por isso; perde: o WAL pode se corromper com o disco cheio de verdade; 2) 0,95: o ext4 reserva 5% ao root, e nesse ponto o usuário já não tem espaço livre; mantém a proteção; 3) deixar 0,9 e só documentar: nada muda; perde: a falha volta a cada disco acima de 90%.
- **Escolhida**: 2.
- **Fonte**: `loki -help` da imagem em uso e `df`: 474 GB no total, 429 GB usados e 21 GB livres para o usuário.

### Resultado (23/12/2026, 16:36)

Aplicado no Floci com o disco em 90,47%: o plan trocou só o Loki, e o `smoke` da pilha gravou a linha de log e a achou em 12 s. O `terraform test` passou com 14 testes.

### O limite desce para 0,93 (23/12/2026, 17:32)

- **Questão**: a revisão do PR mostrou que 0,95 não mantém a proteção. O disco acaba para o usuário em 94,9% (`df -B1`: 429,2 GB usados e 20,7 GB livres, de 474,0 GB), antes do limite.
- **Opções**: 1) manter 0,95 e registrar que equivale a desligar a proteção: usa o disco todo; perde: o WAL pode se corromper; 2) 0,93: o Loki para com cerca de 9 GB livres; perde: numa máquina com o disco entre 93% e 95%, os logs param com espaço ainda disponível.
- **Escolhida**: 2. Substitui a escolha das 16:32.
- **Resultado (17:50)**: aplicado no Floci com o disco em 90,55%; só o Loki foi trocado, o `smoke` da pilha achou a linha de log em 4 s, e o `terraform test` passou com 14 testes.

### A ordem do merge (23/12/2026, 17:31)

- **Questão**: o combinado entre as duas frentes era este PR entrar depois do #142.
- **Opções**: 1) manter a ordem: perde: outra esteira aqui depois do rebase; 2) entrar antes: o `E2E` do #142 reprovou, e ele terá outro push de qualquer forma.
- **Escolhida**: 2, com o acordo da outra frente. Nenhum outro PR entra na `main` até o #142.

### Branches apagadas com commits marcados com `+` (23/12/2026, 16:52)

- **Questão**: a rule `github-tracking` só deixa apagar a branch quando o `git cherry` mostra todos os commits com `-`. Três commits de `feat/GH-124-message-traces` e um de `feat/GH-125-temporal-traces` apareciam com `+`, porque mudaram na resolução de conflitos do #137.
- **Opções**: 1) manter as branches; perde: ficam para trás com conteúdo superado; 2) comparar cada commit com o equivalente na `main` e apagar.
- **Escolhida**: 2. As diferenças eram os totais de exemplos dos contratos, os locks do Gradle regenerados e as linhas do índice. Pontas anotadas: `59a52e365` e `313bbc537`.
