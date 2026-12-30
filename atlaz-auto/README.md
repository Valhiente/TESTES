# ATLAZ Auto — Android OBD2

Projeto Android para diagnóstico **somente leitura** no Volkswagen up! TSI 2015/2016 usando adaptador Bluetooth identificado externamente como “OBD Advanced”.

## Escopo inicial
- Pareamento com dispositivo Bluetooth Classic (SPP/RFCOMM), se o adaptador suportar.
- Detecção não destrutiva do protocolo e identificação do controlador por comandos AT de consulta.
- Leitura OBD-II modo 01: RPM (010C), velocidade (010D), temperatura do líquido de arrefecimento (0105), pressão do coletor (010B), conforme suporte.
- Leitura de DTCs armazenados via modo 03; não apagar códigos automaticamente.
- Histórico local; sem Supabase, login ou assinatura.
- Interface para celular Android. Multimídia fica para etapa posterior.

## Segurança
Não enviar comandos de escrita, codificação, adaptação, reset, programação de ECU ou limpeza de DTC. Não inferir pressão de turbo apenas da pressão absoluta do coletor sem referência barométrica. Exibir dados não suportados como indisponíveis.

## Etapas
1. Estruturar aplicativo Kotlin + Gradle, permissões Android Bluetooth por versão e conexão robusta.
2. Criar camada de transporte e parser ELM327 compatível, com simulador para testes.
3. Validar leitura real com o usuário em veículo estacionado.
4. Interface e armazenamento local.
5. Gerar e testar APK.

## Repositório
Desenvolvimento isolado na branch `feat/atlaz-auto` do repositório `Valhiente/TESTES`. A branch `main` e os arquivos anteriores permanecem preservados. A compatibilidade do hardware ainda precisa ser confirmada em testes.
