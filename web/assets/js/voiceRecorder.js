// Capture micro unifiée Android Chrome/Opera & iPhone Safari : PCM 16 kHz Mono WAV + VAD mobile + normalisation + SpeechRecognition
window.WarshVoiceRecorder = (() => {
    const TARGET_SAMPLE_RATE = 16000;
    const BASE_RMS_SILENCE = 0.0022;
    const MIN_PAUSE_SAMPLES = Math.floor(TARGET_SAMPLE_RATE * 1.2);
    const MAX_CHUNK_SAMPLES = Math.floor(TARGET_SAMPLE_RATE * 3.2);
    const OVERLAP_SAMPLES = Math.floor(TARGET_SAMPLE_RATE * 0.35);
    const PREROLL_SAMPLES = Math.floor(TARGET_SAMPLE_RATE * 0.25);
    const VAD_FRAME_SAMPLES = TARGET_SAMPLE_RATE / 10; // 100ms
    const MIN_TAIL_SAMPLES = Math.floor(TARGET_SAMPLE_RATE * 0.30);

    let audioCtx = null;
    let mediaStream = null;
    let sourceNode = null;
    let processorNode = null;
    let muteGainNode = null;
    let recognition = null;

    let isRecording = false;
    let recordedPcmParts = [];
    let totalRecordedSamples = 0;
    let fullWavUrl = null;
    let fullWavBase64 = '';

    let chunkBuf = new Float32Array(MAX_CHUNK_SAMPLES);
    let chunkFilled = 0;
    let chunkIndex = 0;
    let chunkStartMs = 0;
    let frameSqSum = 0;
    let frameMaxAbs = 0;
    let frameCount = 0;
    let hasSpeech = false;
    let silentFrames = 0;
    let noiseFloorRms = 0.0012;
    let lastReportedSec = -1;

    let srAccumulatedFinal = '';
    let srLastError = '';

    let callbacks = {};

    function downsampleTo16k(input, inputRate) {
        if (inputRate === TARGET_SAMPLE_RATE) return input;
        const ratio = inputRate / TARGET_SAMPLE_RATE;
        const outLen = Math.floor(input.length / ratio);
        const out = new Float32Array(outLen);
        let offsetBuffer = 0;
        for (let i = 0; i < outLen; i++) {
            const nextOffset = Math.round((i + 1) * ratio);
            let sum = 0;
            let count = 0;
            for (let j = offsetBuffer; j < nextOffset && j < input.length; j++) {
                sum += input[j];
                count++;
            }
            out[i] = count > 0 ? sum / count : 0;
            offsetBuffer = nextOffset;
        }
        return out;
    }

    function normalizeSoftChunk(samples) {
        let peak = 0;
        let sqSum = 0;
        for (let i = 0; i < samples.length; i++) {
            const a = Math.abs(samples[i]);
            if (a > peak) peak = a;
            sqSum += samples[i] * samples[i];
        }
        const rms = Math.sqrt(sqSum / Math.max(1, samples.length));
        if (rms < 0.0018 || peak <= 0 || peak >= 0.25) {
            return samples;
        }
        const gain = Math.min(4.0, 0.35 / peak);
        const scaled = new Float32Array(samples.length);
        for (let i = 0; i < samples.length; i++) {
            scaled[i] = Math.max(-0.98, Math.min(0.98, samples[i] * gain));
        }
        return scaled;
    }

    function encodeWavBytes(floatSamples, sampleRate = TARGET_SAMPLE_RATE) {
        const dataBytes = floatSamples.length * 2;
        const buffer = new ArrayBuffer(44 + dataBytes);
        const view = new DataView(buffer);

        const writeStr = (offset, str) => {
            for (let i = 0; i < str.length; i++) view.setUint8(offset + i, str.charCodeAt(i));
        };
        writeStr(0, 'RIFF');
        view.setUint32(4, 36 + dataBytes, true);
        writeStr(8, 'WAVE');
        writeStr(12, 'fmt ');
        view.setUint32(16, 16, true);
        view.setUint16(20, 1, true);
        view.setUint16(22, 1, true);
        view.setUint32(24, sampleRate, true);
        view.setUint32(28, sampleRate * 2, true);
        view.setUint16(32, 2, true);
        view.setUint16(34, 16, true);
        writeStr(36, 'data');
        view.setUint32(40, dataBytes, true);

        let offset = 44;
        for (let i = 0; i < floatSamples.length; i++) {
            const s = Math.max(-1, Math.min(1, floatSamples[i]));
            view.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7FFF, true);
            offset += 2;
        }
        return new Uint8Array(buffer);
    }

    function bytesToBase64(bytes) {
        let binary = '';
        const chunk = 0x8000;
        for (let i = 0; i < bytes.length; i += chunk) {
            binary += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
        }
        return btoa(binary);
    }

    function resetSession() {
        stopInternal(false);
        recordedPcmParts = [];
        totalRecordedSamples = 0;
        if (fullWavUrl) {
            URL.revokeObjectURL(fullWavUrl);
            fullWavUrl = null;
        }
        fullWavBase64 = '';
        chunkFilled = 0;
        chunkIndex = 0;
        chunkStartMs = 0;
        frameSqSum = 0;
        frameMaxAbs = 0;
        frameCount = 0;
        hasSpeech = false;
        silentFrames = 0;
        noiseFloorRms = 0.0012;
        lastReportedSec = -1;
        srAccumulatedFinal = '';
        srLastError = '';
    }

    function emitChunk(samples, startMs, endMs, isFinalTail = false) {
        if (!callbacks.onSpeechChunk) return;
        const normalizedSamples = normalizeSoftChunk(samples);
        const wavBytes = encodeWavBytes(normalizedSamples);
        callbacks.onSpeechChunk({
            index: chunkIndex++,
            wavBase64: bytesToBase64(wavBytes),
            startMs,
            endMs,
            isFinalTail,
        });
    }

    function process16kSamples(samples16k) {
        recordedPcmParts.push(samples16k);
        totalRecordedSamples += samples16k.length;

        const currentTotalMs = Math.floor((totalRecordedSamples * 1000) / TARGET_SAMPLE_RATE);
        const sec = Math.floor(currentTotalMs / 1000);
        if (sec !== lastReportedSec) {
            lastReportedSec = sec;
            callbacks.onDurationSeconds && callbacks.onDurationSeconds(sec);
        }

        for (let i = 0; i < samples16k.length; i++) {
            const s = samples16k[i];
            const absS = s < 0 ? -s : s;
            chunkBuf[chunkFilled++] = s;
            frameSqSum += s * s;
            if (absS > frameMaxAbs) frameMaxAbs = absS;
            frameCount++;

            if (frameCount >= VAD_FRAME_SAMPLES) {
                const rms = Math.sqrt(frameSqSum / frameCount);
                const peak = frameMaxAbs;
                frameSqSum = 0;
                frameMaxAbs = 0;
                frameCount = 0;

                if (!hasSpeech) {
                    noiseFloorRms = noiseFloorRms * 0.85 + Math.min(rms, 0.015) * 0.15;
                } else if (rms < noiseFloorRms) {
                    noiseFloorRms = noiseFloorRms * 0.7 + rms * 0.3;
                }
                const speechThreshold = Math.max(BASE_RMS_SILENCE, noiseFloorRms * 1.65);
                const pauseThreshold = Math.max(BASE_RMS_SILENCE * 0.72, noiseFloorRms * 1.35);
                const peakThreshold = Math.max(0.012, noiseFloorRms * 4.0);

                if (rms >= speechThreshold || peak >= peakThreshold || (hasSpeech && rms >= pauseThreshold)) {
                    hasSpeech = true;
                    silentFrames = 0;
                } else {
                    silentFrames++;
                }

                callbacks.onInputLevel && callbacks.onInputLevel({ rms, maxAbs: peak, hasSpeech });

                if (!hasSpeech && chunkFilled > TARGET_SAMPLE_RATE) {
                    chunkBuf.copyWithin(0, chunkFilled - PREROLL_SAMPLES, chunkFilled);
                    chunkFilled = PREROLL_SAMPLES;
                    chunkStartMs = Math.max(0, currentTotalMs - 250);
                } else if (hasSpeech && chunkFilled >= MIN_PAUSE_SAMPLES && silentFrames >= 3) {
                    emitChunk(chunkBuf.slice(0, chunkFilled), chunkStartMs, currentTotalMs, false);
                    chunkFilled = 0;
                    hasSpeech = false;
                    silentFrames = 0;
                    chunkStartMs = currentTotalMs;
                }
            }

            if (chunkFilled >= MAX_CHUNK_SAMPLES) {
                if (hasSpeech) {
                    emitChunk(chunkBuf.slice(0, chunkFilled), chunkStartMs, currentTotalMs, false);
                }
                chunkBuf.copyWithin(0, MAX_CHUNK_SAMPLES - OVERLAP_SAMPLES, MAX_CHUNK_SAMPLES);
                chunkFilled = OVERLAP_SAMPLES;
                hasSpeech = false;
                silentFrames = 0;
                chunkStartMs = Math.max(0, currentTotalMs - 350);
            }
        }
    }

    function isSpeechRecognitionSupported() {
        return Boolean(window.SpeechRecognition || window.webkitSpeechRecognition);
    }

    function startBrowserSpeechRecognition() {
        const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
        if (!SR) {
            srLastError = 'unsupported';
            callbacks.onBrowserSpeechError && callbacks.onBrowserSpeechError('unsupported');
            return false;
        }
        try {
            recognition = new SR();
            recognition.lang = 'ar-SA';
            recognition.continuous = true;
            recognition.interimResults = true;
            recognition.onresult = (event) => {
                srLastError = '';
                let finalSlice = '';
                let interimSlice = '';
                for (let i = event.resultIndex; i < event.results.length; i++) {
                    const alt = event.results[i][0] ? String(event.results[i][0].transcript || '') : '';
                    if (!alt.trim()) continue;
                    if (event.results[i].isFinal) {
                        finalSlice += (finalSlice ? ' ' : '') + alt.trim();
                    } else {
                        interimSlice += (interimSlice ? ' ' : '') + alt.trim();
                    }
                }
                if (finalSlice) {
                    srAccumulatedFinal = `${srAccumulatedFinal} ${finalSlice}`.trim();
                }
                if ((finalSlice || interimSlice) && callbacks.onBrowserSpeechResult) {
                    const currentTotalMs = Math.floor((totalRecordedSamples * 1000) / TARGET_SAMPLE_RATE);
                    callbacks.onBrowserSpeechResult({
                        finalDelta: finalSlice,
                        finalText: srAccumulatedFinal,
                        interimText: interimSlice,
                        currentTotalMs,
                    });
                }
            };
            recognition.onerror = (ev) => {
                srLastError = (ev && ev.error) ? String(ev.error) : 'sr-error';
                callbacks.onBrowserSpeechError && callbacks.onBrowserSpeechError(srLastError);
                if (srLastError === 'not-allowed' || srLastError === 'audio-capture' || srLastError === 'service-not-allowed') {
                    const sr = recognition;
                    recognition = null;
                    try { sr && sr.stop(); } catch (_) {}
                }
            };
            recognition.onend = () => {
                if (isRecording && recognition && srLastError !== 'not-allowed' && srLastError !== 'audio-capture' && srLastError !== 'service-not-allowed') {
                    setTimeout(() => {
                        if (isRecording && recognition) {
                            try { recognition.start(); } catch (_) {}
                        }
                    }, 120);
                }
            };
            recognition.start();
            return true;
        } catch (err) {
            srLastError = (err && err.message) || 'start-failed';
            callbacks.onBrowserSpeechError && callbacks.onBrowserSpeechError(srLastError);
            return false;
        }
    }

    async function start({
        append = false,
        useBrowserSR = false,
        onDurationSeconds,
        onSpeechChunk,
        onBrowserSpeechResult,
        onBrowserSpeechError,
        onInputLevel,
    }) {
        if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
            throw new Error('SECURE_CONTEXT_OR_MIC_UNSUPPORTED');
        }
        if (!append) resetSession();

        callbacks = { onDurationSeconds, onSpeechChunk, onBrowserSpeechResult, onBrowserSpeechError, onInputLevel };
        srLastError = '';

        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        audioCtx = new AudioCtx();
        if (audioCtx.state === 'suspended') {
            await audioCtx.resume();
        }

        try {
            mediaStream = await navigator.mediaDevices.getUserMedia({
                audio: { echoCancellation: false, noiseSuppression: true, autoGainControl: true },
            });
        } catch (_) {
            mediaStream = await navigator.mediaDevices.getUserMedia({ audio: true });
        }

        sourceNode = audioCtx.createMediaStreamSource(mediaStream);
        processorNode = audioCtx.createScriptProcessor(4096, 1, 1);
        muteGainNode = audioCtx.createGain ? audioCtx.createGain() : null;
        if (muteGainNode) muteGainNode.gain.value = 0;

        processorNode.onaudioprocess = (ev) => {
            if (!isRecording) return;
            const input = ev.inputBuffer.getChannelData(0);
            const resampled = downsampleTo16k(input, audioCtx.sampleRate);
            process16kSamples(resampled);
        };

        sourceNode.connect(processorNode);
        if (muteGainNode) {
            processorNode.connect(muteGainNode);
            muteGainNode.connect(audioCtx.destination);
        } else {
            processorNode.connect(audioCtx.destination);
        }
        isRecording = true;

        if (useBrowserSR) {
            startBrowserSpeechRecognition();
        }
    }

    function buildFullWavData() {
        if (!totalRecordedSamples) return { wavUrl: null, wavBase64: '' };
        const merged = new Float32Array(totalRecordedSamples);
        let pos = 0;
        for (const part of recordedPcmParts) {
            merged.set(part, pos);
            pos += part.length;
        }
        const wavBytes = encodeWavBytes(merged);
        if (fullWavUrl) URL.revokeObjectURL(fullWavUrl);
        fullWavUrl = URL.createObjectURL(new Blob([wavBytes], { type: 'audio/wav' }));
        fullWavBase64 = bytesToBase64(wavBytes);
        return { wavUrl: fullWavUrl, wavBase64: fullWavBase64 };
    }

    function stopInternal(flushTail = true) {
        isRecording = false;
        if (recognition) {
            const sr = recognition;
            recognition = null;
            try { sr.stop(); } catch (_) {}
        }
        if (processorNode) {
            try { processorNode.disconnect(); } catch (_) {}
            processorNode = null;
        }
        if (muteGainNode) {
            try { muteGainNode.disconnect(); } catch (_) {}
            muteGainNode = null;
        }
        if (sourceNode) {
            try { sourceNode.disconnect(); } catch (_) {}
            sourceNode = null;
        }
        if (mediaStream) {
            mediaStream.getTracks().forEach(t => t.stop());
            mediaStream = null;
        }
        if (audioCtx) {
            try { audioCtx.close(); } catch (_) {}
            audioCtx = null;
        }
        if (flushTail && (hasSpeech || chunkFilled >= MIN_TAIL_SAMPLES) && chunkFilled >= MIN_TAIL_SAMPLES) {
            const finalTotalMs = Math.floor((totalRecordedSamples * 1000) / TARGET_SAMPLE_RATE);
            emitChunk(chunkBuf.slice(0, chunkFilled), chunkStartMs, finalTotalMs, true);
        }
        chunkFilled = 0;
        hasSpeech = false;
        silentFrames = 0;
        return buildFullWavData();
    }

    function stop() {
        return stopInternal(true);
    }

    function getFullWavInfo() {
        return { wavUrl: fullWavUrl, wavBase64: fullWavBase64, totalSamples: totalRecordedSamples };
    }

    function getStatus() {
        return { srLastError, srAccumulatedFinal };
    }

    return {
        isSpeechRecognitionSupported,
        start,
        stop,
        resetSession,
        getFullWavInfo,
        getStatus,
    };
})();
