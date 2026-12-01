# Nexus Tube 1.1.0

Cliente Android independente e experimental, com interface nativa AMOLED, busca, destaques, player Media3, favoritos e histórico locais. Usa NewPipe Extractor v0.27.1 (GPL-3.0-or-later) para obter os fluxos disponíveis; não carrega a interface web do YouTube nem integra anúncios próprios. Não oferece login Google, comentários ou inscrições sincronizadas. A disponibilidade dos fluxos depende do serviço; não há garantia de reprodução de todos os vídeos. Respeite os direitos dos criadores e os termos aplicáveis.

## Código-fonte e licenças
Nexus Tube é distribuído sob GPL-3.0-or-later. Código correspondente neste repositório; dependência NewPipe Extractor: https://github.com/TeamNewPipe/NewPipeExtractor/tree/v0.27.1. Media3 e OkHttp são Apache-2.0. Veja COPYING.

## Build
JDK 17, Gradle 8.9, Android SDK 35. Execute gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug. A compilação experimental usa assinatura de debug, que pode variar por execução. Se a instalação de atualização falhar, será necessário desinstalar a versão anterior.
