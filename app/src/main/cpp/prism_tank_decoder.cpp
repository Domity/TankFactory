#include "prism_tank_common.h"

namespace prism {

namespace {

inline uint32_t halo_of(const Params& params) {
    return params.iterations > 0 ? static_cast<uint32_t>(params.iterations) * 2 + 2 : 0;
}

void expand(const Params& params, const uint8_t* source, size_t source_stride,
            uint8_t* frame, uint8_t* mask, uint8_t* active, uint32_t width, uint32_t height) {
    const Lut lut(params.table);
    const uint8x8_t weight_r = vdup_n_u8(77);
    const uint8x8_t weight_g = vdup_n_u8(150);
    const uint8x8_t weight_b = vdup_n_u8(29);
    const uint8x16_t lower = vdupq_n_u8(static_cast<uint8_t>(params.lower));
    const uint8x16_t upper = vdupq_n_u8(static_cast<uint8_t>(params.upper));
    const uint8x16x4_t fill{
            vdupq_n_u8(params.fill[0]), vdupq_n_u8(params.fill[1]),
            vdupq_n_u8(params.fill[2]), vdupq_n_u8(params.fill[3])};
    const auto gray_half = [&](uint8x8_t r, uint8x8_t g, uint8x8_t b) {
        return vshrn_n_u16(vmlal_u8(vmlal_u8(vmull_u8(r, weight_r), g, weight_g), b, weight_b), 8);
    };

    for (uint32_t y = 0; y < height; ++y) {
        const uint8_t* in = source + static_cast<size_t>(y) * source_stride;
        uint8_t* out = frame + static_cast<size_t>(y) * width * 4;
        uint8_t* mask_row = mask + static_cast<size_t>(y) * width;
        uint8_t holes = 0;

        uint32_t x = 0;
        for (; x + 16 <= width; x += 16) {
            const uint8x16x4_t pixels = vld4q_u8(in + x * 4);
            const uint8x16_t gray = vcombine_u8(
                    gray_half(vget_low_u8(pixels.val[0]), vget_low_u8(pixels.val[1]),
                              vget_low_u8(pixels.val[2])),
                    gray_half(vget_high_u8(pixels.val[0]), vget_high_u8(pixels.val[1]),
                              vget_high_u8(pixels.val[2])));
            const uint8x16_t keep = vandq_u8(vcgeq_u8(gray, lower), vcleq_u8(gray, upper));
            const uint8x16x4_t result{
                    vbslq_u8(keep, lut(pixels.val[0]), fill.val[0]),
                    vbslq_u8(keep, lut(pixels.val[1]), fill.val[1]),
                    vbslq_u8(keep, lut(pixels.val[2]), fill.val[2]),
                    vbslq_u8(keep, pixels.val[3], fill.val[3])};
            vst4q_u8(out + x * 4, result);
            const uint8x16_t hole = vshrq_n_u8(vmvnq_u8(keep), 7);
            vst1q_u8(mask_row + x, hole);
            holes |= vmaxvq_u8(hole);
        }
        for (; x < width; ++x) {
            const uint8_t* pixel = in + x * 4;
            uint8_t* target = out + x * 4;
            if (kept(params, pixel)) {
                target[0] = params.table[pixel[0]];
                target[1] = params.table[pixel[1]];
                target[2] = params.table[pixel[2]];
                target[3] = pixel[3];
                mask_row[x] = 0;
            } else {
                memcpy(target, params.fill, 4);
                mask_row[x] = 1;
                holes = 1;
            }
        }
        active[y] = holes;
    }
}

void diffuse(const uint8_t* input, uint8_t* output, const uint8_t* mask, uint8_t* next_mask,
             const uint8_t* active, uint8_t* next_active, int width, int height) {
    const size_t stride = static_cast<size_t>(width) * 4;
    for (int y = 0; y < height; ++y) {
        const size_t row = static_cast<size_t>(y) * width;
        if (active[y] == 0) {
            next_active[y] = 0;
            memset(next_mask + row, 0, width);
            continue;
        }
        uint8_t remaining = 0;
        for (int x = 0; x < width; ++x) {
            const uint8_t* in = input + (row + x) * 4;
            uint8_t* out = output + (row + x) * 4;
            next_mask[row + x] = 0;
            if (mask[row + x] == 0) {
                memcpy(out, in, 4);
                continue;
            }
            int32_t sum_r = 0, sum_g = 0, sum_b = 0, total = 0;
            for (int i = 0; i < kNeighborCount; ++i) {
                const int nx = x + kOffsetX[i];
                const int ny = y + kOffsetY[i];
                if (nx < 0 || nx >= width || ny < 0 || ny >= height) continue;
                if (mask[static_cast<size_t>(ny) * width + nx] != 0) continue;
                const uint8_t* neighbor = input + static_cast<size_t>(ny) * stride + nx * 4;
                sum_r += neighbor[0] * kWeight[i];
                sum_g += neighbor[1] * kWeight[i];
                sum_b += neighbor[2] * kWeight[i];
                total += kWeight[i];
            }
            if (total == 0) {
                memcpy(out, in, 4);
                next_mask[row + x] = 1;
                remaining = 1;
                continue;
            }
            const int32_t half = total >> 1;
            out[0] = static_cast<uint8_t>((sum_r + half) / total);
            out[1] = static_cast<uint8_t>((sum_g + half) / total);
            out[2] = static_cast<uint8_t>((sum_b + half) / total);
            out[3] = in[3];
        }
        next_active[y] = remaining;
    }
}

}

size_t scratch_size(const Params& params) {
    const size_t side = kTile + 2 * halo_of(params);
    return side * side * 10 + side * 2;
}

void decode_region(uint8_t* scratch, const Params& params, const Pixels& source,
                   uint32_t x, uint32_t y, uint32_t width, uint32_t height,
                   uint8_t* output, size_t output_stride) {
    const uint32_t halo = halo_of(params);
    const uint32_t x0 = x > halo ? x - halo : 0;
    const uint32_t y0 = y > halo ? y - halo : 0;
    const uint32_t region_width = std::min(source.width, x + width + halo) - x0;
    const uint32_t region_height = std::min(source.height, y + height + halo) - y0;
    const size_t side = kTile + 2 * halo;
    const size_t area = side * side;
    const size_t stride = static_cast<size_t>(region_width) * 4;
    uint8_t* frame = scratch;
    uint8_t* swap = frame + area * 4;
    uint8_t* mask = swap + area * 4;
    uint8_t* next_mask = mask + area;
    uint8_t* active = next_mask + area;
    uint8_t* next_active = active + side;

    expand(params, source.data + static_cast<size_t>(y0) * source.stride + x0 * 4, source.stride,
           frame, mask, active, region_width, region_height);
    for (int i = 0; i < params.iterations && memchr(active, 1, region_height) != nullptr; ++i) {
        diffuse(frame, swap, mask, next_mask, active, next_active,
                static_cast<int>(region_width), static_cast<int>(region_height));
        for (uint32_t row = 0; row < region_height; ++row) {
            if (active[row] != 0) memcpy(frame + row * stride, swap + row * stride, stride);
        }
        std::swap(mask, next_mask);
        std::swap(active, next_active);
    }
    for (uint32_t row = 0; row < height; ++row) {
        memcpy(output + row * output_stride,
               frame + (y - y0 + row) * stride + static_cast<size_t>(x - x0) * 4,
               static_cast<size_t>(width) * 4);
    }
}

}

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_decode(
        JNIEnv* env, jobject, jobject source_bitmap, jobject output_bitmap,
        jint lower, jint upper, jint fill, jint iterations, jbyteArray table) {
    using prism::kTile;
    prism::Params params;
    prism::load_params(env, params, lower, upper, fill, iterations, table);
    const Pixels source = lock_pixels(env, source_bitmap);
    const Pixels output = lock_pixels(env, output_bitmap);
    const uint32_t columns = (source.width + kTile - 1) / kTile;
    const uint32_t rows = (source.height + kTile - 1) / kTile;

    parallel_rows(columns * rows, [&](uint32_t begin, uint32_t end) {
        auto* scratch = static_cast<uint8_t*>(malloc(prism::scratch_size(params)));
        for (uint32_t tile = begin; tile < end; ++tile) {
            const uint32_t x = tile % columns * kTile;
            const uint32_t y = tile / columns * kTile;
            prism::decode_region(
                    scratch, params, source, x, y,
                    std::min(kTile, source.width - x), std::min(kTile, source.height - y),
                    output.data + static_cast<size_t>(y) * output.stride + x * 4, output.stride);
        }
        free(scratch);
    });

    AndroidBitmap_unlockPixels(env, output_bitmap);
    AndroidBitmap_unlockPixels(env, source_bitmap);
}
