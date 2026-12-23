#ifndef TANKFACTORY_PRISM_TANK_COMMON_H
#define TANKFACTORY_PRISM_TANK_COMMON_H

#include <arm_neon.h>

#include "common.h"

namespace prism {

constexpr int kTableSize = 256;
constexpr uint32_t kTile = 512;

constexpr int kNeighborCount = 24;
constexpr int8_t kOffsetX[kNeighborCount] = {
        -1, 1, 0, 0, -1, 1, -1, 1,
        -2, 2, 0, 0, -2, 2, -2, 2,
        -1, 1, -2, 2, -1, 1, -2, 2};
constexpr int8_t kOffsetY[kNeighborCount] = {
        0, 0, -1, 1, -1, 1, 1, -1,
        0, 0, -2, 2, -2, 2, 2, -2,
        -2, 2, -1, 1, 2, -2, 1, -1};
constexpr int32_t kWeight[kNeighborCount] = {
        6065, 6065, 6065, 6065, 3679, 3679, 3679, 3679,
        1353, 1353, 1353, 1353, 183, 183, 183, 183,
        821, 821, 821, 821, 821, 821, 821, 821};

struct Params {
    uint8_t table[kTableSize];
    uint8_t fill[4];
    int lower;
    int upper;
    int iterations;
};

inline void load_params(JNIEnv* env, Params& params, jint lower, jint upper, jint fill,
                        jint iterations, jbyteArray table) {
    env->GetByteArrayRegion(table, 0, kTableSize, reinterpret_cast<jbyte*>(params.table));
    memcpy(params.fill, &fill, 4);
    params.lower = lower;
    params.upper = upper;
    params.iterations = iterations;
}

inline int luma(const uint8_t* pixel) {
    return (77 * pixel[0] + 150 * pixel[1] + 29 * pixel[2]) >> 8;
}

inline bool kept(const Params& params, const uint8_t* pixel) {
    const int gray = luma(pixel);
    return gray >= params.lower && gray <= params.upper;
}

struct Lut {
    uint8x16x4_t quarters[4];

    explicit Lut(const uint8_t* table) {
        for (int q = 0; q < 4; ++q) {
            for (int i = 0; i < 4; ++i) quarters[q].val[i] = vld1q_u8(table + q * 64 + i * 16);
        }
    }

    __attribute__((always_inline))
    uint8x16_t operator()(uint8x16_t index) const {
        uint8x16_t result = vqtbl4q_u8(quarters[0], index);
        result = vorrq_u8(result, vqtbl4q_u8(quarters[1], vsubq_u8(index, vdupq_n_u8(64))));
        result = vorrq_u8(result, vqtbl4q_u8(quarters[2], vsubq_u8(index, vdupq_n_u8(128))));
        return vorrq_u8(result, vqtbl4q_u8(quarters[3], vsubq_u8(index, vdupq_n_u8(192))));
    }
};

size_t scratch_size(const Params& params);

void decode_region(uint8_t* scratch, const Params& params, const Pixels& source,
                   uint32_t x, uint32_t y, uint32_t width, uint32_t height,
                   uint8_t* output, size_t output_stride);

}

#endif
