cmake_minimum_required(VERSION 3.22.1)

project("phoenix-daemon"
        VERSION 1.0
        DESCRIPTION "Phoenix Daemon Core Library"
        LANGUAGES C CXX)

# Gradle -DJAVA_CLASS=com/kx/nh/<generated>. Source header keeps the readable default.
if(JAVA_CLASS)
    add_compile_definitions(JAVA_CLASS="${JAVA_CLASS}")
endif()

# 基础编译标志
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# 公共编译标志
set(COMMON_FLAGS
        -Wall
        -Wextra
        -Wno-register
        -fvisibility=hidden
        -fvisibility-inlines-hidden
        -fno-rtti
        -fno-exceptions
        -fomit-frame-pointer
        -fno-unwind-tables
        -fno-stack-protector
)

# OLLVM 仅在 Release 生效；Debug 忽略 ENABLE_OLLVM
option(ENABLE_OLLVM "Enable OLLVM obfuscation (Release only)" OFF)
set(OLLVM_ACTIVE OFF)

# 发布版本特定标志
if (NOT CMAKE_BUILD_TYPE STREQUAL "Debug")
    set(COMMON_FLAGS ${COMMON_FLAGS}
            -O3
            -flto
            -fdata-sections
            -ffunction-sections
            -DNDEBUG
    )
    option(ENABLE_LOG "Enable LOG in release build" ON)

    if (ENABLE_LOG)
        add_definitions(-DENABLE_LOG=1)
    endif ()

    set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,--gc-sections -Wl,--strip-all -Wl,--exclude-libs,ALL")

    if (${ANDROID_ABI} STREQUAL "armeabi-v7a")
        set(COMMON_FLAGS ${COMMON_FLAGS}
                -marm
                -march=armv7-a
                -mfpu=neon
                -mfloat-abi=softfp
        )
        set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,--fix-cortex-a8")
    elseif (${ANDROID_ABI} STREQUAL "arm64-v8a")
        set(COMMON_FLAGS ${COMMON_FLAGS}
                -march=armv8-a
        )
    endif ()

    if (ENABLE_OLLVM)
        # Match nmm-protect: only inject OLLVM flags after a real compiler probe.
        include(CheckCXXSourceCompiles)
        set(CMAKE_REQUIRED_FLAGS "-mllvm -sobf")
        check_cxx_source_compiles("int main() { return 0; }" HAS_OLLVM_SOBF)
        unset(CMAKE_REQUIRED_FLAGS)

        if (HAS_OLLVM_SOBF)
            set(OLLVM_ACTIVE ON)
            message(STATUS "OLLVM: MAX protection enabled (Release)")
            add_definitions(-DENABLE_OLLVM=1)
            list(REMOVE_ITEM COMMON_FLAGS -flto)
            # 全局字符串加密（强制）
            list(APPEND COMMON_FLAGS -mllvm -sobf)
        else ()
            message(WARNING "OLLVM requested but unsupported by this compiler; compiling normally")
        endif ()
    else ()
        message(STATUS "OLLVM: disabled (Release)")
    endif ()
else ()
    message(STATUS "OLLVM: skipped (Debug build ignores ENABLE_OLLVM)")
endif ()

string(REPLACE ";" " " COMMON_FLAGS_STR "${COMMON_FLAGS}")
set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} ${COMMON_FLAGS_STR}")
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} ${COMMON_FLAGS_STR} -std=c++20")

set(CMAKE_VERBOSE_MAKEFILE ON)

get_filename_component(UTILS_DIR "${CMAKE_CURRENT_SOURCE_DIR}/utils" ABSOLUTE)
file(GLOB_RECURSE SRC_FILES "${CMAKE_CURRENT_SOURCE_DIR}/*.cpp")
file(GLOB_RECURSE UTIL_FILES "${UTILS_DIR}/*.cpp")

if (NOT DEFINED LIB_NAME)
    set(LIB_NAME "phoenix-daemon")
endif ()

add_library(${LIB_NAME} SHARED
        ${SRC_FILES}
        ${UTIL_FILES}
)

target_include_directories(${LIB_NAME} PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}
        ${UTILS_DIR}
)

target_link_libraries(${LIB_NAME}
        PRIVATE
        android
        dl
        m
        OpenSLES
)

target_link_libraries(${LIB_NAME} PRIVATE log)
message(STATUS "Linking with log library")

set_target_properties(${LIB_NAME} PROPERTIES
        CXX_STANDARD 20
        CXX_STANDARD_REQUIRED ON
        CXX_EXTENSIONS OFF
        POSITION_INDEPENDENT_CODE ON
        VISIBILITY_INLINES_HIDDEN ON
)

target_link_options(${LIB_NAME} PRIVATE "-Wl,-z,max-page-size=16384")

# ===== Release + ENABLE_OLLVM：分层最强保护（经单文件实测，保活回归验证） =====
# L3 MAX(annotate): JNI_OnLoad / n_do_daemon / n_spawn_jvm_guard / n_spawn_watchdog
# L2 HEAVY(annotate): raw_binder 导出函数 / hidden_api 核心
# L2 MEDIUM(文件): art.cpp
# L1 LIGHT(文件): self / main
# L0 GLOBAL: 全部 .cpp sobf
# 注: raw_binder 文件级+igv 会 clang SIGSEGV；audio_keepalive 文件级亦不稳定
if (OLLVM_ACTIVE)
    set(OLLVM_FILE_MEDIUM "-mllvm;-fla;-mllvm;-bcf;-mllvm;-bcf_prob=90;-mllvm;-sub")
    set(OLLVM_FILE_LIGHT "-mllvm;-fla;-mllvm;-bcf;-mllvm;-bcf_prob=75;-mllvm;-sub")
    set_source_files_properties(art.cpp PROPERTIES COMPILE_OPTIONS "${OLLVM_FILE_MEDIUM}")
    set_source_files_properties(self.cpp main.cpp PROPERTIES COMPILE_OPTIONS "${OLLVM_FILE_LIGHT}")
    message(STATUS "OLLVM tier: sobf global + L3(4 fn) + L2(art/heavy fn) + L1(self/main)")
endif ()
