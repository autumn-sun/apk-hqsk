#include "audio_keepalive.h"
#include "logger.h"

#include <SLES/OpenSLES.h>
#include <SLES/OpenSLES_Android.h>
#include <cmath>
#include <cstring>
#include <atomic>

// 44100Hz stereo PCM16 — 与样本一致
#define SAMPLE_RATE     44100
#define CHANNELS        2
#define BUFFER_FRAMES   4096
#define BUFFER_SIZE     (BUFFER_FRAMES * CHANNELS * sizeof(int16_t))
#define NUM_BUFFERS     2
#define FREQUENCY       100.0   // 100Hz 正弦波
#define AMPLITUDE       327     // ~-40dB (32767 * 0.01)

static SLObjectItf g_engineObj = nullptr;
static SLEngineItf g_engine = nullptr;
static SLObjectItf g_outputMixObj = nullptr;
static SLObjectItf g_playerObj = nullptr;
static SLPlayItf g_play = nullptr;
static SLAndroidSimpleBufferQueueItf g_bufferQueue = nullptr;
static std::atomic<bool> g_running{false};

static int16_t g_buffers[NUM_BUFFERS][BUFFER_FRAMES * CHANNELS];
static int g_currentBuffer = 0;
static uint32_t g_phase = 0; // 正弦波相位计数器

static void fill_buffer(int16_t *buf, int frames) {
    // 100Hz 正弦波，极低振幅（-40dB），人耳几乎不可闻但 AudioFlinger 识别为有效数据
    for (int i = 0; i < frames; i++) {
        double t = (double) g_phase / SAMPLE_RATE;
        int16_t sample = (int16_t)(AMPLITUDE * sin(2.0 * M_PI * FREQUENCY * t));
        buf[i * CHANNELS] = sample;         // left
        buf[i * CHANNELS + 1] = sample;     // right
        g_phase++;
        if (g_phase >= SAMPLE_RATE) g_phase = 0; // 周期重置避免溢出
    }
}

static void buffer_callback(SLAndroidSimpleBufferQueueItf bq, void *) {
    if (!g_running.load()) return;
    int16_t *buf = g_buffers[g_currentBuffer];
    fill_buffer(buf, BUFFER_FRAMES);
    (*bq)->Enqueue(bq, buf, BUFFER_SIZE);
    g_currentBuffer = (g_currentBuffer + 1) % NUM_BUFFERS;
}

void as0() {
    if (g_running.load()) return;

    SLresult r;

    // 1. Create engine
    r = slCreateEngine(&g_engineObj, 0, nullptr, 0, nullptr, nullptr);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] slCreateEngine failed: %d", (int)r); return; }
    r = (*g_engineObj)->Realize(g_engineObj, SL_BOOLEAN_FALSE);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] engine Realize failed"); return; }
    r = (*g_engineObj)->GetInterface(g_engineObj, SL_IID_ENGINE, &g_engine);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] GetInterface ENGINE failed"); return; }

    // 2. Create output mix
    r = (*g_engine)->CreateOutputMix(g_engine, &g_outputMixObj, 0, nullptr, nullptr);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] CreateOutputMix failed"); return; }
    r = (*g_outputMixObj)->Realize(g_outputMixObj, SL_BOOLEAN_FALSE);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] outputMix Realize failed"); return; }

    // 3. Create buffer queue player (USAGE_MEDIA + CONTENT_TYPE_MUSIC)
    SLDataLocator_AndroidSimpleBufferQueue locBufq = {
        SL_DATALOCATOR_ANDROIDSIMPLEBUFFERQUEUE, NUM_BUFFERS
    };
    SLDataFormat_PCM formatPcm = {
        SL_DATAFORMAT_PCM,
        CHANNELS,
        SL_SAMPLINGRATE_44_1,
        SL_PCMSAMPLEFORMAT_FIXED_16,
        SL_PCMSAMPLEFORMAT_FIXED_16,
        SL_SPEAKER_FRONT_LEFT | SL_SPEAKER_FRONT_RIGHT,
        SL_BYTEORDER_LITTLEENDIAN
    };
    SLDataSource audioSrc = {&locBufq, &formatPcm};

    SLDataLocator_OutputMix locOutMix = {SL_DATALOCATOR_OUTPUTMIX, g_outputMixObj};
    SLDataSink audioSnk = {&locOutMix, nullptr};

    const SLInterfaceID ids[] = {SL_IID_BUFFERQUEUE, SL_IID_VOLUME, SL_IID_ANDROIDCONFIGURATION};
    const SLboolean req[] = {SL_BOOLEAN_TRUE, SL_BOOLEAN_FALSE, SL_BOOLEAN_TRUE};

    r = (*g_engine)->CreateAudioPlayer(g_engine, &g_playerObj, &audioSrc, &audioSnk, 3, ids, req);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] CreateAudioPlayer failed: %d", (int)r); return; }

    // 设置 AndroidConfiguration：USAGE_MEDIA + CONTENT_TYPE_MUSIC（对齐样本，OPPO DiracDetectSceneService 识别）
    SLAndroidConfigurationItf configItf = nullptr;
    if ((*g_playerObj)->GetInterface(g_playerObj, SL_IID_ANDROIDCONFIGURATION, &configItf) == SL_RESULT_SUCCESS && configItf) {
        SLint32 streamType = SL_ANDROID_STREAM_MEDIA;  // STREAM_MUSIC
        (*configItf)->SetConfiguration(configItf, SL_ANDROID_KEY_STREAM_TYPE, &streamType, sizeof(SLint32));
        LOGD("[audio_ka] Set STREAM_TYPE=MEDIA");
    }

    r = (*g_playerObj)->Realize(g_playerObj, SL_BOOLEAN_FALSE);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] player Realize failed"); return; }

    // 4. Get play & buffer queue interfaces
    r = (*g_playerObj)->GetInterface(g_playerObj, SL_IID_PLAY, &g_play);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] GetInterface PLAY failed"); return; }
    r = (*g_playerObj)->GetInterface(g_playerObj, SL_IID_BUFFERQUEUE, &g_bufferQueue);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] GetInterface BUFFERQUEUE failed"); return; }

    // 5. Set volume low (OpenSLES volume interface, if available)
    SLVolumeItf vol = nullptr;
    if ((*g_playerObj)->GetInterface(g_playerObj, SL_IID_VOLUME, &vol) == SL_RESULT_SUCCESS && vol) {
        (*vol)->SetVolumeLevel(vol, -2000); // -20dB (millibel)
    }

    // 6. Register callback & enqueue initial buffers
    r = (*g_bufferQueue)->RegisterCallback(g_bufferQueue, buffer_callback, nullptr);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] RegisterCallback failed"); return; }

    g_running.store(true);
    g_phase = 0;
    g_currentBuffer = 0;

    // Fill and enqueue initial buffers
    for (int i = 0; i < NUM_BUFFERS; i++) {
        fill_buffer(g_buffers[i], BUFFER_FRAMES);
        (*g_bufferQueue)->Enqueue(g_bufferQueue, g_buffers[i], BUFFER_SIZE);
    }

    // 7. Start playing
    r = (*g_play)->SetPlayState(g_play, SL_PLAYSTATE_PLAYING);
    if (r != SL_RESULT_SUCCESS) { LOGE("[audio_ka] SetPlayState PLAYING failed"); return; }

    LOGD("[audio_ka] OpenSLES active push started: 44100Hz stereo 100Hz sine -40dB");
}

void as1() {
    g_running.store(false);
    if (g_playerObj) {
        if (g_play) (*g_play)->SetPlayState(g_play, SL_PLAYSTATE_STOPPED);
        (*g_playerObj)->Destroy(g_playerObj);
        g_playerObj = nullptr; g_play = nullptr; g_bufferQueue = nullptr;
    }
    if (g_outputMixObj) { (*g_outputMixObj)->Destroy(g_outputMixObj); g_outputMixObj = nullptr; }
    if (g_engineObj) { (*g_engineObj)->Destroy(g_engineObj); g_engineObj = nullptr; g_engine = nullptr; }
    LOGD("[audio_ka] stopped");
}
