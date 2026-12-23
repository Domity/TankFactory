#include <cstdio>

#include "common.h"

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_lsbtank_LsbTankCoder_embed(
        JNIEnv* env, jobject, jobject tank_bitmap, jbyteArray payload, jint compress) {
    const jsize size = env->GetArrayLength(payload);
    char header[40];
    const int header_size =
            snprintf(header, sizeof(header), "%d\x01hidden.webp\x01image/webp", size) + 1;
    const Pixels tank = lock_pixels(env, tank_bitmap);
    auto* pixels = reinterpret_cast<uint32_t*>(tank.data);
    const size_t count = static_cast<size_t>(tank.width) * tank.height;
    auto* data = static_cast<const uint8_t*>(env->GetPrimitiveArrayCritical(payload, nullptr));

    const auto* cursor = reinterpret_cast<const uint8_t*>(header);
    const uint8_t* end = cursor + header_size;
    size_t pending = static_cast<size_t>(size);
    const uint32_t keep = 0xFFu << compress;
    uint32_t fifo = 0;
    int bits = 0;
    const auto hide = [&](uint32_t color) {
        if (bits < compress) {
            if (cursor == end) {
                cursor = data;
                end = data + pending;
                pending = 0;
            }
            if (cursor != end) fifo |= static_cast<uint32_t>(*cursor++) << (24 - bits);
            bits += 8;
        }
        const uint32_t hidden = (color & keep) | (fifo >> (32 - compress));
        fifo <<= compress;
        bits -= compress;
        return hidden;
    };

    pixels[0] = 0xFF000300u | (pixels[0] & 0x00F8F8F8u) | (static_cast<uint32_t>(compress) << 16);
    for (size_t i = 1; i < count; ++i) {
        const uint32_t pixel = pixels[i];
        const uint32_t r = hide(pixel & 0xFF);
        const uint32_t g = hide((pixel >> 8) & 0xFF);
        const uint32_t b = hide((pixel >> 16) & 0xFF);
        pixels[i] = 0xFF000000u | (b << 16) | (g << 8) | r;
    }

    env->ReleasePrimitiveArrayCritical(payload, const_cast<uint8_t*>(data), JNI_ABORT);
    AndroidBitmap_unlockPixels(env, tank_bitmap);
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_domity_tankfactory_lsbtank_LsbTankCoder_extract(
        JNIEnv* env, jobject, jobject tank_bitmap) {
    const Pixels tank = lock_pixels(env, tank_bitmap);
    const auto* pixels = reinterpret_cast<const uint32_t*>(tank.data);
    const size_t count = static_cast<size_t>(tank.width) * tank.height;
    const uint32_t compress = (pixels[0] >> 16) & 7;
    const uint32_t mask = (1u << compress) - 1;
    jbyteArray payload = nullptr;
    uint8_t* data = nullptr;
    size_t size = 0;
    size_t written = 0;
    uint32_t fifo = 0;
    uint32_t bits = 0;
    int state = 0;
    const auto take = [&](uint32_t color) __attribute__((always_inline)) {
        fifo = (fifo << compress) | (color & mask);
        bits += compress;
        if (bits >= 8) {
            bits -= 8;
            const auto byte = static_cast<uint8_t>(fifo >> bits);
            if (__builtin_expect(state == 3, 1)) {
                data[written++] = byte;
                return written == size;
            }
            if (state == 2) {
                if (byte == 0) state = 3;
            } else if (state == 1) {
                if (byte == 1) state = 2;
            } else if (byte >= '0' && byte <= '9') {
                size = size * 10 + (byte - '0');
            } else {
                if (byte != 1 || size == 0 || size > count * 3) return true;
                payload = env->NewByteArray(static_cast<jsize>(size));
                if (payload == nullptr) return true;
                data = static_cast<uint8_t*>(env->GetPrimitiveArrayCritical(payload, nullptr));
                state = 1;
            }
        }
        return false;
    };

    if ((pixels[0] & 0x0707) == 0x0300 && compress != 0) {
        for (size_t i = 1; i < count; ++i) {
            const uint32_t pixel = pixels[i];
            if (take(pixel) || take(pixel >> 8) || take(pixel >> 16)) break;
        }
    }

    if (data != nullptr) env->ReleasePrimitiveArrayCritical(payload, data, 0);
    AndroidBitmap_unlockPixels(env, tank_bitmap);
    return payload;
}
