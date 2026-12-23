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
