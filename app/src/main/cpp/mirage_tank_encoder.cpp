#include "common.h"

namespace {

inline int luma(int r, int g, int b) {
    return (r * 19595 + g * 38469 + b * 7471 + 32768) >> 16;
}

inline int mul_q12(int value, int factor) {
    return (value * factor + 2048) >> 12;
}

inline int to_q12(float value) {
    return static_cast<int>(value * 4096.0f);
}

template <typename Pixel>
void encode(JNIEnv* env, jobject cover_bitmap, jobject inner_bitmap, jobject output_bitmap,
            const Pixel& pixel) {
    const Pixels cover = lock_pixels(env, cover_bitmap);
    const Pixels inner = lock_pixels(env, inner_bitmap);
    const Pixels output = lock_pixels(env, output_bitmap);
    parallel_rows(output.height, [=](size_t begin, size_t end) {
        for (size_t y = begin; y < end; ++y) {
            const uint8_t* __restrict c = cover.data + y * cover.stride;
            const uint8_t* __restrict i = inner.data + y * inner.stride;
            uint8_t* __restrict o = output.data + y * output.stride;
            for (size_t x = 0; x < output.width; ++x) pixel(c + x * 4, i + x * 4, o + x * 4);
        }
    });
    AndroidBitmap_unlockPixels(env, output_bitmap);
    AndroidBitmap_unlockPixels(env, inner_bitmap);
    AndroidBitmap_unlockPixels(env, cover_bitmap);
}

}

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_miragetank_MirageTankCoder_encodeGray(
        JNIEnv* env, jobject, jobject cover_bitmap, jobject inner_bitmap, jobject output_bitmap,
        jfloat cover_gain, jfloat inner_gain, jint threshold) {
    const int cover_k = to_q12(cover_gain);
    const int inner_k = to_q12(inner_gain);
    encode(env, cover_bitmap, inner_bitmap, output_bitmap,
           [=](const uint8_t* c, const uint8_t* i, uint8_t* o) {
               const int bright = std::clamp(
                       (luma(c[0], c[1], c[2]) * cover_k) >> 12, threshold, 255);
               const int dark = std::min((luma(i[0], i[1], i[2]) * inner_k) >> 12, threshold);
               o[0] = o[1] = o[2] = static_cast<uint8_t>(dark);
               o[3] = static_cast<uint8_t>(255 - bright + dark);
           });
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_miragetank_MirageTankCoder_encodeColor(
        JNIEnv* env, jobject, jobject cover_bitmap, jobject inner_bitmap, jobject output_bitmap,
        jfloat inner_scale, jfloat cover_scale, jfloat inner_desat, jfloat cover_desat,
        jfloat inner_weight) {
    const int scale_i = to_q12(inner_scale);
    const int scale_c = to_q12(1.0f - cover_scale);
    const int desat_i = to_q12(inner_desat);
    const int desat_c = to_q12(cover_desat);
    const int weight_i = to_q12(inner_weight);
    encode(env, cover_bitmap, inner_bitmap, output_bitmap,
           [=](const uint8_t* c, const uint8_t* i, uint8_t* o) {
               const int inner_gray = mul_q12(luma(i[0], i[1], i[2]), scale_i);
               const int cover_gray = 255 - mul_q12(255 - luma(c[0], c[1], c[2]), scale_c);
               const int alpha = std::clamp(255 + inner_gray - cover_gray, 0, 255);
               for (int k = 0; k < 3; ++k) {
                   const int inner_scaled = mul_q12(i[k], scale_i);
                   const int inner_value =
                           inner_scaled + mul_q12(inner_gray - inner_scaled, desat_i);
                   const int cover_scaled = 255 - mul_q12(255 - c[k], scale_c);
                   const int cover_value =
                           cover_scaled + mul_q12(cover_gray - cover_scaled, desat_c);
                   const int base = alpha - 255 + cover_value;
                   o[k] = static_cast<uint8_t>(std::clamp(
                           mul_q12(inner_value - base, weight_i) + base, 0, alpha));
               }
               o[3] = static_cast<uint8_t>(alpha);
           });
}
