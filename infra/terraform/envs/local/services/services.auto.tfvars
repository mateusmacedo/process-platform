# Registro versionado dos serviços de container (L4): estágio, peso no ALB e
# faixa reservada de prioridades (cada serviço usa priority e priority + 1).
# Hoje nenhum serviço roda em container; cada serviço novo reserva aqui uma
# faixa de 10 prioridades a partir de 100 e um NodePort a partir de 30100.
#
# Estágios (ADR 0008): { ec2 = 100 } é o estágio 1, { ecs = 100 } o 2 e
# { eks = 100 } o 3 (este exige enable_eks = true na plataforma). Migração
# blue/green, um apply por passo: { ec2 = 100, ecs = 0 } sobe o novo fora do
# roteamento, { ec2 = 50, ecs = 50 } divide, { ec2 = 0, ecs = 100 } tira o
# antigo da regra e { ecs = 100 } o destrói.
services = {}
