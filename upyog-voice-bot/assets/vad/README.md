# Vendored Voice Activity Detection (VAD) Assets

These binary/JS runtime files are vendored locally in `assets/vad/` (instead of loading from a CDN) so that UPYOG Voice Assistant works behind strict API Gateways / Zuul / offline enterprise networks without CORS or 401 errors.

## Components

1. **Silero VAD (`silero_vad.onnx`)**
   - **Source**: `snakers4/silero-vad` (<https://github.com/snakers4/silero-vad>)
   - **Version**: v5 ONNX opset-16 16 kHz model
   - **License**: MIT License
   - **Usage**: Loaded locally via `/assets/vad/silero_vad.onnx` by `BargeInController` in `assets/audio-barge-in.js` for Channel B speech detection during `SPEAKING`.

2. **ONNX Runtime Web (`ort.wasm.min.js`, `ort-wasm-simd-threaded.mjs`, `ort-wasm-simd-threaded.wasm`)**
   - **Source**: `microsoft/onnxruntime` (`onnxruntime-web` npm package)
   - **Version**: `v1.19.2` (verified in `ort.wasm.min.js` header)
   - **License**: MIT License (Copyright (c) Microsoft Corporation)
   - **Usage**: Executes `silero_vad.onnx` client-side in WebAssembly with local `wasmPaths` pointing to `/assets/vad/`.
