# Stilo Launcher (MVP — Modo Simulação)

Launcher automotivo em Kotlin + Jetpack Compose com simulação de telemetria OBD2, cards personalizáveis (salvos em DataStore), gaveta de aplicativos reais do Android, player interativo e leitura de mensagens do WhatsApp via Text-to-Speech (TTS).

## Como gerar o APK (2 opções)

### Opção 1 — Android Studio (no PC)
1. Extraia este ZIP e abra a pasta `StiloLauncher` no **Android Studio**.
2. Aguarde o Gradle sincronizar as dependências.
3. No menu superior, clique em **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. O arquivo pronto estará em `app/build/outputs/apk/debug/app-debug.apk`.
5. Copie o APK para um pendrive ou Google Drive e instale na multimídia Android.

### Opção 2 — Sem instalar Android Studio (via GitHub Actions)
1. Crie um repositório no GitHub e suba o conteúdo da pasta `StiloLauncher`.
2. Abra a aba **Actions** no GitHub e execute o workflow **Build Debug APK** (ou ele roda automaticamente no `push`).
3. Em ~2 minutos, baixe o artefato **StiloLauncher-debug-apk** pronto para instalar.

## O que testar no Modo Simulação
- **Telemetria animada:** RPM, velocidade, troca de marchas (1ª a 5ª), temperatura, carga e consumo instantâneo/médio variando em tempo real.
- **Personalizar cards:** segure qualquer um dos 3 cards inferiores para trocar a métrica (a escolha fica salva mesmo após reiniciar).
- **Notificações + Voz (TTS):** toque em **Ouvir** no card do WhatsApp ou abra a **Engrenagem** na barra lateral para disparar uma notificação flutuante de teste e o alerta de superaquecimento (104 °C).
- **Gaveta de apps e Navegação:** abre os aplicativos reais instalados na multimídia (incluindo Waze/Google Maps).
