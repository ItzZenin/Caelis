# Caelis

A proactive personal assistant for Android, inspired by Claude Duet. The name is Latin for
"in the heavens". Caelis is designed to be honest: it says when it doesn't know something, it never invents results, and everything it
remembers about you is visible and deletable.

## Features

- Chat that streams replies, in one main thread plus separate channels that all share the same memory
- Multiple providers you can switch between from the chat header:
  - Anthropic (Claude), OpenAI, Google Gemini
  - Any OpenAI-compatible endpoint: OpenRouter, Groq, Mistral, Ollama / LM Studio on your LAN, or custom
  - On-device: llama.cpp (b13546) running any .gguf file fully offline
  - The "fetch models" button lists the model IDs each endpoint actually offers
- Proactive behaviour
  - Daily morning brief at a time you choose (WorkManager, posted in the thread plus a notification)
  - Due-task reminders (checked every 15 min, no model call needed)
  - Optional read-only access to the phone's calendar, used in briefs
- Tasks tab (Active / Later / Done) that you share with Caelis
- Memory tab: everything Caelis has remembered, fully editable
- Actions work with any provider, including small local models: the model appends hidden tags
  like `[[remember: …]]`, `[[task: … | due: 2026-12-21 18:00]]` and `[[done: …]]`
- API keys are encrypted with an AES-GCM key held in the Android Keystore
- Animations: the laurel draws itself on the splash, the flame breathes and flickers,
  thinking dots, animated message insertion, animated provider switcher and send/stop button

## Build

The toolchain is set up by `tools/setup.sh`: a portable JDK 21, NDK 30.0.16248370,
CMake 4.4.5, the Android 37.2 SDK platform, and the llama.cpp submodule.

    export JAVA_HOME="$PWD/tools/jdk21"
    ./gradlew :app:assembleDebug          # -> app/build/outputs/apk/debug/app-debug.apk
    ./gradlew :app:assembleRelease        # minified, debug-signed (swap in your own keystore)

The first build compiles llama.cpp, which takes a while. By default only arm64-v8a is built. To also
run on an x86_64 emulator, set `caelis.abis=arm64-v8a,x86_64` in gradle.properties.

llama.cpp is a git submodule pinned to b13546. Clone with `git clone --recursive`, or run
`git submodule update --init` (setup.sh does this for you). To update it:
`cd app/src/main/cpp/llama.cpp && git fetch --depth 1 origin tag bNNNNN && git checkout bNNNNN`, then commit.

## Using a local model

1. Download a small instruct GGUF, e.g. a Q4_K_M quant of Llama 3.2 3B Instruct, Qwen3 4B or Gemma 3 4B
   (roughly 2–3 GB). 1–4B models are the practical range for phones.
2. Settings → On-device model → Import .gguf. You can also copy the file over USB into
   `Android/data/com.caelis.app/files/models/`.
3. Pick "On-device (llama.cpp)" in the provider switcher.

Notes: the KV cache is reused between turns, so follow-ups are fast. Chat templates come from the
GGUF's own Jinja template via llama.cpp's common library. When a conversation outgrows the context
window, the oldest turns are dropped.

## Project layout

    app/src/main/cpp/caelis_llama.cpp   JNI bridge (llama_batch_ext / llama_process API, prefix-cache reuse, UTF-8-safe streaming)
    app/src/main/cpp/CMakeLists.txt      builds llama.cpp + ggml CPU variants (dotprod/i8mm/SVE picked at runtime)
    llm/                                 provider interface, Anthropic / OpenAI-compatible / Gemini / Local, ProviderManager
    agent/Agent.kt                       system prompt, memory/tasks/calendar context, action tags
    agent/Workers.kt                     morning brief + reminders (WorkManager) and notifications
    data/                                JSON-file store, models, Keystore vault
    ui/                                  Compose UI: chat, tasks, memory, settings, animated logo
    design/                              logo.svg and the source icons + licences (Lucide ISC, Tabler MIT)

## Not built yet (ideas for v2)

- Email / Slack / Drive connectors (OAuth) so briefs can include inbox items
- Tool calling via each provider's native API, and web search
- Voice messages (speech-to-text) and reading replies aloud
- A cloud "computer" or browser agent. Duet has one; Caelis intentionally runs on-device.
