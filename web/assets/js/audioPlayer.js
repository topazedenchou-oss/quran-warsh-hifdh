// Lecteur audio HTML5 multi-récitateurs Warsh + découpage Al-Hosary compatible Android & iOS Safari
window.WarshAudio = (() => {
    const RECITERS = [
        {
            id: 'hosary_warsh',
            nameAr: 'محمود خليل الحصري (ورش)',
            baseUrl: 'https://cdn.mp3quran.net/audio/mahmoud-husary/r3/',
            hasAyahTimings: true,
        },
        {
            id: 'ibrahim_dosary',
            nameAr: 'إبراهيم الدوسري (ورش)',
            baseUrl: 'https://everyayah.com/data/warsh/warsh_ibrahim_aldosary_128kbps/',
            hasAyahTimings: false,
        },
        {
            id: 'abdulbasit_warsh',
            nameAr: 'عبد الباسط عبد الصمد (ورش)',
            baseUrl: 'https://everyayah.com/data/warsh/warsh_Abdul_Basit_128kbps/',
            hasAyahTimings: false,
        },
    ];

    const audio = new Audio();
    audio.preload = 'metadata';

    const userAudio = new Audio();
    userAudio.preload = 'metadata';

    const state = {
        isPlaying: false,
        hasMedia: false,
        activeAyahId: null,
        selectedReciterId: 'hosary_warsh',
        speed: 1.0,
        repeatPerAyah: 1,
        loopStartAyahId: null,
        loopEndAyahId: null,
        isPlayingUserRec: false,
    };

    let queue = [];
    let currentIdx = 0;
    let repeatCount = 1;
    let currentClipEndSec = null;
    let currentUrl = '';
    let userSegmentEndSec = null;
    let listeners = new Set();

    function notify() {
        const snap = { ...state, reciters: RECITERS };
        listeners.forEach(fn => fn(snap));
    }

    function subscribe(fn) {
        listeners.add(fn);
        fn({ ...state, reciters: RECITERS });
        return () => listeners.delete(fn);
    }

    function seekAndPlay(el, url, startSec) {
        const isSameUrl = currentUrl === url && el.src && el.readyState >= 1;
        if (isSameUrl) {
            try {
                if (startSec !== null) el.currentTime = startSec;
            } catch (_) {}
            el.playbackRate = state.speed;
            el.play().catch(() => {});
            return;
        }
        currentUrl = url;
        el.src = url;
        el.load();

        const onReady = () => {
            el.removeEventListener('loadedmetadata', onReady);
            el.removeEventListener('canplay', onReady);
            if (startSec !== null && startSec > 0) {
                try { el.currentTime = startSec; } catch (_) {}
            }
            el.playbackRate = state.speed;
            el.play().catch(() => {});
        };
        el.addEventListener('loadedmetadata', onReady);
        el.addEventListener('canplay', onReady);
        // Déclenchement dans le geste utilisateur pour iOS Safari
        el.play().catch(() => {});
    }

    function playItemAt(index) {
        if (index < 0 || index >= queue.length) {
            stopPlayback();
            return;
        }
        currentIdx = index;
        const item = queue[index];
        state.hasMedia = true;
        state.activeAyahId = item.ayahId;
        currentClipEndSec = item.endMs !== null ? item.endMs / 1000.0 : null;
        const startSec = item.startMs !== null ? item.startMs / 1000.0 : 0;
        seekAndPlay(audio, item.url, startSec);
        notify();
    }

    function advanceNextAuto() {
        if (repeatCount < state.repeatPerAyah) {
            repeatCount++;
            playItemAt(currentIdx);
            return;
        }
        repeatCount = 1;

        if (state.loopStartAyahId !== null && state.loopEndAyahId !== null) {
            const startIdx = queue.findIndex(q => q.ayahId === state.loopStartAyahId);
            const endIdx = queue.findIndex(q => q.ayahId === state.loopEndAyahId);
            if (startIdx >= 0 && endIdx >= startIdx && currentIdx >= endIdx) {
                playItemAt(startIdx);
                return;
            }
        }

        if (currentIdx + 1 < queue.length) {
            playItemAt(currentIdx + 1);
        } else {
            state.isPlaying = false;
            notify();
        }
    }

    audio.addEventListener('play', () => { state.isPlaying = true; notify(); });
    audio.addEventListener('pause', () => { state.isPlaying = false; notify(); });
    audio.addEventListener('ended', () => advanceNextAuto());
    audio.addEventListener('timeupdate', () => {
        if (currentClipEndSec !== null && !audio.paused && audio.currentTime >= currentClipEndSec - 0.06) {
            audio.pause();
            advanceNextAuto();
        }
    });

    userAudio.addEventListener('play', () => { state.isPlayingUserRec = true; notify(); });
    userAudio.addEventListener('pause', () => { state.isPlayingUserRec = false; notify(); });
    userAudio.addEventListener('ended', () => { state.isPlayingUserRec = false; notify(); });
    userAudio.addEventListener('timeupdate', () => {
        if (userSegmentEndSec !== null && !userAudio.paused && userAudio.currentTime >= userSegmentEndSec) {
            userAudio.pause();
            userSegmentEndSec = null;
            state.isPlayingUserRec = false;
            notify();
        }
    });

    function buildQueue(ayahs, audioMap, reciter) {
        const items = [];
        if (reciter.hasAyahTimings) {
            for (const a of ayahs) {
                const m = audioMap[a.id] || audioMap[String(a.id)];
                if (!m || m.hosaryEndMs <= m.hosaryStartMs) continue;
                const surahCode = String(a.surahId).padStart(3, '0');
                items.push({
                    ayahId: a.id,
                    url: `${reciter.baseUrl}${surahCode}.mp3`,
                    startMs: m.hosaryStartMs,
                    endMs: m.hosaryEndMs,
                });
            }
        } else {
            const seen = new Set();
            for (const a of ayahs) {
                const m = audioMap[a.id] || audioMap[String(a.id)];
                if (!m || seen.has(m.mp3FileCode)) continue;
                seen.add(m.mp3FileCode);
                items.push({
                    ayahId: a.id,
                    url: `${reciter.baseUrl}${m.mp3FileCode}.mp3`,
                    startMs: null,
                    endMs: null,
                });
            }
        }
        return items;
    }

    function playAyahs(ayahs, audioMap, startAyahId = null) {
        stopUserRecording();
        const reciter = RECITERS.find(r => r.id === state.selectedReciterId) || RECITERS[0];
        const items = buildQueue(ayahs, audioMap, reciter);
        if (!items.length) return;
        queue = items;
        repeatCount = 1;
        let idx = startAyahId ? items.findIndex(q => q.ayahId === startAyahId) : 0;
        if (idx < 0) idx = 0;
        playItemAt(idx);
    }

    function playHosaryCorrection(ayah, mapEntry) {
        if (!ayah || !mapEntry) return;
        stopUserRecording();
        state.selectedReciterId = 'hosary_warsh';
        const surahCode = String(ayah.surahId).padStart(3, '0');
        queue = [{
            ayahId: ayah.id,
            url: `${RECITERS[0].baseUrl}${surahCode}.mp3`,
            startMs: mapEntry.hosaryStartMs,
            endMs: mapEntry.hosaryEndMs,
        }];
        repeatCount = 1;
        playItemAt(0);
    }

    function togglePlayPause() {
        if (!state.hasMedia) return;
        if (audio.paused) {
            audio.playbackRate = state.speed;
            audio.play().catch(() => {});
        } else {
            audio.pause();
        }
    }

    function stopPlayback() {
        audio.pause();
        currentUrl = '';
        currentClipEndSec = null;
        queue = [];
        repeatCount = 1;
        state.isPlaying = false;
        state.hasMedia = false;
        state.activeAyahId = null;
        state.loopStartAyahId = null;
        state.loopEndAyahId = null;
        notify();
    }

    function nextAyah() {
        if (currentIdx + 1 < queue.length) {
            repeatCount = 1;
            playItemAt(currentIdx + 1);
        }
    }

    function prevAyah() {
        if (currentIdx > 0) {
            repeatCount = 1;
            playItemAt(currentIdx - 1);
        }
    }

    function setReciter(id, ayahs, audioMap) {
        state.selectedReciterId = id;
        const activeId = state.activeAyahId;
        if (state.hasMedia && ayahs && audioMap) {
            playAyahs(ayahs, audioMap, activeId);
        } else {
            notify();
        }
    }

    function setSpeed(spd) {
        state.speed = spd;
        audio.playbackRate = spd;
        notify();
    }

    function cycleRepeat() {
        state.repeatPerAyah = state.repeatPerAyah === 1 ? 3 : (state.repeatPerAyah === 3 ? 5 : 1);
        repeatCount = 1;
        notify();
    }

    function cycleLoop() {
        const hasLoop = state.loopStartAyahId !== null && state.loopEndAyahId !== null;
        if (hasLoop) {
            state.loopStartAyahId = null;
            state.loopEndAyahId = null;
        } else if (state.loopStartAyahId === null) {
            state.loopStartAyahId = state.activeAyahId;
        } else {
            state.loopEndAyahId = state.activeAyahId;
        }
        notify();
    }

    function toggleUserRecording(blobUrl) {
        if (!blobUrl) return;
        stopPlayback();
        userSegmentEndSec = null;
        if (state.isPlayingUserRec) {
            userAudio.pause();
        } else {
            if (userAudio.src !== blobUrl) {
                userAudio.src = blobUrl;
            }
            userAudio.currentTime = 0;
            userAudio.play().catch(() => {});
        }
    }

    function playUserSegment(blobUrl, startMs, endMs) {
        if (!blobUrl) return;
        stopPlayback();
        userSegmentEndSec = endMs > startMs ? endMs / 1000.0 : null;
        const startSec = Math.max(0, startMs / 1000.0);
        if (userAudio.src !== blobUrl) {
            userAudio.src = blobUrl;
            userAudio.load();
            const onReady = () => {
                userAudio.removeEventListener('loadedmetadata', onReady);
                try { userAudio.currentTime = startSec; } catch (_) {}
                userAudio.play().catch(() => {});
            };
            userAudio.addEventListener('loadedmetadata', onReady);
            userAudio.play().catch(() => {});
        } else {
            try { userAudio.currentTime = startSec; } catch (_) {}
            userAudio.play().catch(() => {});
        }
    }

    function stopUserRecording() {
        userAudio.pause();
        userSegmentEndSec = null;
        state.isPlayingUserRec = false;
        notify();
    }

    return {
        RECITERS,
        subscribe,
        playAyahs,
        playHosaryCorrection,
        togglePlayPause,
        stopPlayback,
        nextAyah,
        prevAyah,
        setReciter,
        setSpeed,
        cycleRepeat,
        cycleLoop,
        toggleUserRecording,
        playUserSegment,
        stopUserRecording,
    };
})();
