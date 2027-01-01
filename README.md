# HrrmCraft 0.1.2 Alpha
Minecraft Java 1.21.11 • NeoForge 21.11.48 • Java 21.

This release consolidates the latest tested development builds into a single public patch since 0.1.1.

## Changes
- Free-text conversations with resident names, jobs, gender, contextual memories and reputation. A world host can run the optional local Qwen 2.5 1.5B model; the contextual fallback works without it. No cloud API keys or quotas.
- Shift + right-click opens a side conversation panel with replies above the resident; normal right-click still uses vanilla trading.
- Clear localized village screens, item icons, resident navigation, and a map of terrain and neighboring village territories by chunk.
- Role-dependent material contracts, delivery progress, rewards, a first-steps HUD, banking and physical copper, gold and diamond coins.
- Residents have male or female identities, native profession outfits and a distinct mayor appearance.
- New village-built houses have appropriate floors. Old mod-built structures receive safe floor improvements when materials are available.
- A compact timber and stone town hall with a spruce roof, chimney, covered porch, six glass blocks in upper windows and a furnished interior. Existing intact halls from development builds are glazed without demolition.
- Native villager sounds for major interactions and duties; no external voice synthesis.

## How to install
Back up your world. Remove all previous HrrmCraft JARs. Install hrrmcraft-0.1.2.jar in the mods directory of your Minecraft 1.21.11 NeoForge 21.11.48 instance. Client and server need the same version. Java 21 is required. This is an alpha: long-running multiplayer and every possible third-party mod combination are not fully tested.

The model is not embedded in the mod. On the host, run Qwen 2.5 1.5B Instruct with llama.cpp or Ollama using the local OpenAI-compatible endpoint http://127.0.0.1:11434/v1/chat/completions. Default model alias: qwen2.5:1.5b. The model service binds to loopback; dialogue does not leave the host. Hosts without a model use the limited contextual fallback. No paid service is required. Clients joining a host do not need a separate model.

Shift-right-click a resident to chat. Shift-right-click the village bell or right-click the notice board for management, and right-click the map stand for the map. Accept a job, hold requested resources, and choose Deliver.

## Development and disclosure
The project was created with substantial generative AI assistance (Astra and Codex), including the majority of code and some assets. The optional local model also uses generative AI for free-text dialogue. The human project owner directs design, testing, and release decisions. All Rights Reserved. No claim is made that the code was manually authored.

Build with JDK 21 and gradlew.bat build (or ./gradlew build on Linux). The -Pqa runGameTestServer flag includes isolated game tests; never use -Pqa when building a distributable JAR. All 18 unit tests and 3 required game tests passed in development.
