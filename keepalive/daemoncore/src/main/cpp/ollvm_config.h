#ifndef OLLVM_CONFIG_H
#define OLLVM_CONFIG_H

#ifdef ENABLE_OLLVM
// split / 全局 heavy 与 sobf 叠加会 SIGSEGV；icall/ibr/igv 为 annotate 上限
#define OLLVM_MAX_PROTECT __attribute__((annotate("fla bcf sub icall ibr igv")))
// 无 icall/ibr：适合 raw_binder / hidden_api 等 JNI 密集路径
#define OLLVM_HEAVY_PROTECT __attribute__((annotate("fla bcf sub igv")))
#define OLLVM_MEDIUM_PROTECT __attribute__((annotate("fla bcf sub")))
#else
#define OLLVM_MAX_PROTECT
#define OLLVM_HEAVY_PROTECT
#define OLLVM_MEDIUM_PROTECT
#endif

#endif // OLLVM_CONFIG_H
