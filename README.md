# Nexus Tube 1.0.0

Cliente Android independente, não oficial, que abre a interface web móvel do YouTube em uma WebView com tema escuro e filtro experimental de anúncios. Sem servidor, sem coleta de credenciais e sem anúncios próprios.

## Limitações
Não é o APK oficial do YouTube. Algumas opções exclusivas do aplicativo oficial não existem na versão web. Login Google em WebView pode ser bloqueado; autenticação deve ocorrer no navegador externo e a sessão não é transferida. O filtro de anúncios pode falhar com anúncios integrados ao vídeo e mudanças do serviço. Respeite os termos do YouTube e os direitos dos criadores.

## Build
JDK 17, Gradle 8.9, Android SDK 35. Execute gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug. O APK é gerado em app/build/outputs/apk/debug/. O workflow publica uma versão de teste assinada com chave de debug; atualizações podem exigir reinstalação se a chave mudar.
