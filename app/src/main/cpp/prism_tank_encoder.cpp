#include <jni.h>
#include <android/bitmap.h>
#include <arm_neon.h>
#include <cstdint>

#include "prism_tank_common.h"

namespace {

using prism::ChannelTable;
using prism::kMaxThreads;
using prism::kTableSize;
using prism::load_channel_table;
using prism::lookup;
using prism::resolve_thread_count;
using prism::run_rows;

const uint8_t kCoverMaskEven[16] = {
        0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00,
        0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00};
const uint8_t kCoverMaskOdd[16] = {
        0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF,
        0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF};

struct EncodeTask {
    const uint8_t* cover;
    const uint8_t* secret;
    int cover_stride;
    int secret_stride;
    const ChannelTable* cover_table;
    const ChannelTable* secret_table;
    const uint8_t* cover_flat;
    const uint8_t* secret_flat;
    uint8_t* output;
    uint32_t output_stride;
    uint32_t width;
    uint32_t start_row;
    uint32_t end_row;
};

void* encode_worker(void* arg) {
    const auto* task = static_cast<const EncodeTask*>(arg);
    const uint32_t width = task->width;
    const ChannelTable& cover_table = *task->cover_table;
    const ChannelTable& secret_table = *task->secret_table;
    const uint8_t* cover_flat = task->cover_flat;
    const uint8_t* secret_flat = task->secret_flat;

    for (uint32_t y = task->start_row; y < task->end_row; ++y) {
        const uint8_t* cover_row = task->cover + static_cast<size_t>(y) * task->cover_stride;
        const uint8_t* secret_row = task->secret + static_cast<size_t>(y) * task->secret_stride;
        uint8_t* out_row = task->output + static_cast<size_t>(y) * task->output_stride;
        const uint8x16_t mask = vld1q_u8((y & 1u) ? kCoverMaskOdd : kCoverMaskEven);

        uint32_t x = 0;
        for (; x + 16 <= width; x += 16) {
            const uint8x16x4_t cover = vld4q_u8(cover_row + static_cast<size_t>(x) * 4);
            const uint8x16x4_t secret = vld4q_u8(secret_row + static_cast<size_t>(x) * 4);

            const uint8x16x4_t result{
                    vbslq_u8(mask, lookup(cover_table, cover.val[0]), lookup(secret_table, secret.val[0])),
                    vbslq_u8(mask, lookup(cover_table, cover.val[1]), lookup(secret_table, secret.val[1])),
                    vbslq_u8(mask, lookup(cover_table, cover.val[2]), lookup(secret_table, secret.val[2])),
                    vbslq_u8(mask, cover.val[3], secret.val[3])};
            vst4q_u8(out_row + static_cast<size_t>(x) * 4, result);
        }

        for (; x < width; ++x) {
            const size_t offset = static_cast<size_t>(x) * 4;
            const bool take_cover = (((x + y) & 1u) == 0u);
            const uint8_t* in = take_cover ? cover_row + offset : secret_row + offset;
            const uint8_t* table = take_cover ? cover_flat : secret_flat;
            uint8_t* out = out_row + offset;
            out[0] = table[in[0]];
            out[1] = table[in[1]];
            out[2] = table[in[2]];
            out[3] = in[3];
        }
    }
    return nullptr;
}

void unlock_all(JNIEnv* env, jobject cover, jobject secret, jobject output) {
    if (output != nullptr) AndroidBitmap_unlockPixels(env, output);
    if (secret != nullptr) AndroidBitmap_unlockPixels(env, secret);
    if (cover != nullptr) AndroidBitmap_unlockPixels(env, cover);
}

bool lock_input(JNIEnv* env, jobject bitmap, uint32_t width, uint32_t height,
                AndroidBitmapInfo& info, void** pixels) {
    if (AndroidBitmap_getInfo(env, bitmap, &info) < 0) return false;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return false;
    if (info.width != width || info.height != height) return false;
    return AndroidBitmap_lockPixels(env, bitmap, pixels) >= 0;
}

}

extern "C" JNIEXPORT jboolean JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_encodeNative(
        JNIEnv* env, jobject,
        jobject cover_bitmap, jobject secret_bitmap, jobject output_bitmap,
        jbyteArray level_tables) {

    if (cover_bitmap == nullptr || secret_bitmap == nullptr) return JNI_FALSE;

    AndroidBitmapInfo out_info;
    if (AndroidBitmap_getInfo(env, output_bitmap, &out_info) < 0) return JNI_FALSE;
    if (out_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return JNI_FALSE;
    const uint32_t width = out_info.width;
    const uint32_t height = out_info.height;
    if (width == 0 || height == 0) return JNI_FALSE;

    if (env->GetArrayLength(level_tables) < 2 * kTableSize) return JNI_FALSE;
    uint8_t tables[2 * kTableSize];
    env->GetByteArrayRegion(level_tables, 0, 2 * kTableSize,
                            reinterpret_cast<jbyte*>(tables));

    AndroidBitmapInfo cover_info, secret_info;
    void* cover_pixels = nullptr;
    void* secret_pixels = nullptr;
    if (!lock_input(env, cover_bitmap, width, height, cover_info, &cover_pixels)) return JNI_FALSE;
    if (!lock_input(env, secret_bitmap, width, height, secret_info, &secret_pixels)) {
        unlock_all(env, cover_bitmap, nullptr, nullptr);
        return JNI_FALSE;
    }

    void* out_pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, output_bitmap, &out_pixels) < 0) {
        unlock_all(env, cover_bitmap, secret_bitmap, nullptr);
        return JNI_FALSE;
    }

    const uint8_t* cover_flat = tables;
    const uint8_t* secret_flat = tables + kTableSize;
    ChannelTable cover_table;
    ChannelTable secret_table;
    load_channel_table(cover_flat, cover_table);
    load_channel_table(secret_flat, secret_table);

    const int thread_count = resolve_thread_count(height);
    if (thread_count <= 0) {
        unlock_all(env, cover_bitmap, secret_bitmap, output_bitmap);
        return JNI_FALSE;
    }

    EncodeTask tasks[kMaxThreads];
    for (int i = 0; i < thread_count; ++i) {
        EncodeTask& task = tasks[i];
        task.cover = static_cast<const uint8_t*>(cover_pixels);
        task.secret = static_cast<const uint8_t*>(secret_pixels);
        task.cover_stride = static_cast<int>(cover_info.stride);
        task.secret_stride = static_cast<int>(secret_info.stride);
        task.cover_table = &cover_table;
        task.secret_table = &secret_table;
        task.cover_flat = cover_flat;
        task.secret_flat = secret_flat;
        task.output = static_cast<uint8_t*>(out_pixels);
        task.output_stride = out_info.stride;
        task.width = width;
    }
    run_rows<EncodeTask, encode_worker>(tasks, height, thread_count);

    unlock_all(env, cover_bitmap, secret_bitmap, output_bitmap);
    return JNI_TRUE;
}
