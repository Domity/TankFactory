#ifndef TANKFACTORY_COMMON_H
#define TANKFACTORY_COMMON_H

#include <jni.h>
#include <android/bitmap.h>
#include <pthread.h>
#include <unistd.h>
#include <algorithm>
#include <cstdint>
#include <cstdlib>
#include <cstring>

struct Pixels {
    uint8_t* data;
    uint32_t width;
    uint32_t height;
    uint32_t stride;
};

inline Pixels lock_pixels(JNIEnv* env, jobject bitmap) {
    AndroidBitmapInfo info;
    void* data;
    AndroidBitmap_getInfo(env, bitmap, &info);
    AndroidBitmap_lockPixels(env, bitmap, &data);
    return {static_cast<uint8_t*>(data), info.width, info.height, info.stride};
}

constexpr uint32_t kMaxThreads = 8;

static const uint32_t kThreads =
        std::min(kMaxThreads, static_cast<uint32_t>(sysconf(_SC_NPROCESSORS_ONLN)));

template <typename Body>
void parallel_rows(uint32_t rows, const Body& body) {
    struct Span {
        const Body* body;
        uint32_t begin;
        uint32_t end;
        pthread_t thread;
    };
    const auto run = [](void* arg) __attribute__((noinline)) -> void* {
        const auto* span = static_cast<const Span*>(arg);
        const Body local = *span->body;
        [[clang::always_inline]] local(span->begin, span->end);
        return nullptr;
    };
    const uint32_t count = std::min(rows, kThreads);
    Span spans[kMaxThreads];
    uint32_t cursor = 0;
    for (uint32_t i = 0; i < count; ++i) {
        Span& span = spans[i];
        span.body = &body;
        span.begin = cursor;
        cursor += rows / count + (i < rows % count);
        span.end = cursor;
        if (i + 1 < count) pthread_create(&span.thread, nullptr, run, &span);
    }
    run(&spans[count - 1]);
    for (uint32_t i = 0; i + 1 < count; ++i) pthread_join(spans[i].thread, nullptr);
}

#endif
