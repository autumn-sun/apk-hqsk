#ifndef KEEPALIVE_AUDIO_KEEPALIVE_H
#define KEEPALIVE_AUDIO_KEEPALIVE_H

/**
 * Native OpenSLES 音频保活：active push 模式持续向 AudioFlinger 写 PCM 数据。
 * 对齐样本：OPPO cgroup freezer 冻结 app 后，AudioFlinger mixer 仍从 shared memory 读数据
 * → buffer underrun 时通过 binder 回调唤醒 app → checkZenmodePid 触发 → important case 持续。
 * Java MediaPlayer 的被动 callback 模式做不到（callback 线程在 app cgroup 内，被冻后停止）。
 */
void as0();
void as1();

#endif // KEEPALIVE_AUDIO_KEEPALIVE_H
