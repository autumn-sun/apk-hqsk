#ifndef KEEPALIVE_RAW_BINDER_H
#define KEEPALIVE_RAW_BINDER_H

#include <stdint.h>

/**
 * Raw binder openContentUri → caller=null 拉起 CP 宿主进程
 */
int raw_binder_open_content_uri(const char *uri);

/**
 * Raw binder getContentProvider(code22) → 拉起未启动的 provider 宿主进程（真正能复活的事务）。
 * authority 不带 content:// 前缀，如 "cn.jpush.keepalive.otvgwpssh"。caller=null 对齐样本。
 */
int raw_binder_get_content_provider(const char *authority);

/**
 * Raw binder setApplicationEnabledSetting: 解除 FLAG_STOPPED (enabled=1)
 * 对齐样本: force-stop 后先解除 stopped 再 openContentUri 拉主进程
 * transaction code 由 Java 反射注入 g_set_enabled_code（SDK33 实测=82）
 */
int raw_binder_set_enabled(const char *packageName);

// Globals
extern uint32_t g_ams_handle;
extern uint32_t g_open_content_uri_code;
extern uint32_t g_get_content_provider_code;
extern uint32_t g_set_enabled_code;
extern const char *g_open_content_uri_str;

#endif // KEEPALIVE_RAW_BINDER_H
