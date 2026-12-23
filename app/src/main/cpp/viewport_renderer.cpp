#include "viewport_renderer.h"

namespace viewport {

namespace {

inline uint8_t to_byte(double value) {
    if (value <= 0.0) return 0;
    if (value >= 255.0) return 255;
    return static_cast<uint8_t>(value + 0.5);
}

}

void free_mips(MipChain& chain) {
    for (int i = 0; i < chain.count; ++i) free(chain.levels[i].pixels);
    chain.count = 0;
}

void extend_mips(MipChain& chain) {
    for (;;) {
        const MipLevel source = chain.levels[chain.count - 1];
        if (source.width == 1 && source.height == 1) return;
        const uint32_t width = (source.width + 1) / 2;
        const uint32_t height = (source.height + 1) / 2;
        auto* pixels = static_cast<uint8_t*>(malloc(static_cast<size_t>(width) * height * 4));
        parallel_rows(height, [=](uint32_t begin, uint32_t end) {
            for (uint32_t dy = begin; dy < end; ++dy) {
                const uint32_t y1 = std::min(source.height, dy * 2 + 2);
                for (uint32_t dx = 0; dx < width; ++dx) {
                    const uint32_t x1 = std::min(source.width, dx * 2 + 2);
                    uint32_t sum[4] = {};
                    for (uint32_t y = dy * 2; y < y1; ++y) {
                        for (uint32_t x = dx * 2; x < x1; ++x) {
                            const uint8_t* in = source.pixels +
                                    (static_cast<size_t>(y) * source.width + x) * 4;
                            for (int c = 0; c < 4; ++c) sum[c] += in[c];
                        }
                    }
                    const uint32_t count = (y1 - dy * 2) * (x1 - dx * 2);
                    uint8_t* out = pixels + (static_cast<size_t>(dy) * width + dx) * 4;
                    for (int c = 0; c < 4; ++c) {
                        out[c] = static_cast<uint8_t>((sum[c] + count / 2) / count);
                    }
                }
            }
        });
        chain.levels[chain.count++] = {width, height, pixels};
    }
}

void render_mips(const MipChain& chain, uint32_t source_width, uint32_t source_height,
                 const Pixels& output, double left, double top, double scale) {
    int index = 0;
    while (index < chain.count - 1) {
        const MipLevel& candidate = chain.levels[index];
        const double block = std::max(
                static_cast<double>(source_width) / candidate.width,
                static_cast<double>(source_height) / candidate.height);
        if (block * scale >= 1.0) break;
        ++index;
    }
    const MipLevel& level = chain.levels[index];
    const int32_t max_x = static_cast<int32_t>(level.width) - 1;
    const int32_t max_y = static_cast<int32_t>(level.height) - 1;
    const double step = 1.0 / scale;
    const double scale_x = static_cast<double>(level.width) / source_width;
    const double scale_y = static_cast<double>(level.height) / source_height;

    parallel_rows(output.height, [=](uint32_t begin, uint32_t end) {
        for (uint32_t oy = begin; oy < end; ++oy) {
            uint8_t* out_row = output.data + static_cast<size_t>(oy) * output.stride;
            const double sy0 = top + oy * step;
            if (sy0 + step <= 0.0 || sy0 >= source_height) {
                memset(out_row, 0, static_cast<size_t>(output.width) * 4);
                continue;
            }
            double sy = sy0 + 0.5 * step;
            if (sy < 0.0) sy = 0.0;
            if (sy >= source_height) sy = source_height - 1e-6;
            const double fy = sy * scale_y - 0.5;
            const auto y0 = static_cast<int32_t>(floor(fy));
            const auto wy = static_cast<float>(fy - y0);
            const uint8_t* row0 = level.pixels +
                    static_cast<size_t>(std::clamp(y0, 0, max_y)) * level.width * 4;
            const uint8_t* row1 = level.pixels +
                    static_cast<size_t>(std::clamp(y0 + 1, 0, max_y)) * level.width * 4;
            const double row_w0 = 1.0 - wy;
            const double row_w1 = wy;

            double sx = left;
            for (uint32_t ox = 0; ox < output.width; ++ox) {
                uint8_t* out = out_row + static_cast<size_t>(ox) * 4;
                const double sx_end = sx + step;
                if (sx_end <= 0.0 || sx >= source_width) {
                    memset(out, 0, 4);
                    sx = sx_end;
                    continue;
                }
                double center = sx + 0.5 * step;
                if (center < 0.0) center = 0.0;
                if (center >= source_width) center = source_width - 1e-6;
                sx = sx_end;

                const double fx = center * scale_x - 0.5;
                const auto x0 = static_cast<int32_t>(floor(fx));
                const double wx = fx - x0;
                const uint8_t* p00 = row0 + static_cast<size_t>(std::clamp(x0, 0, max_x)) * 4;
                const uint8_t* p01 = row0 + static_cast<size_t>(std::clamp(x0 + 1, 0, max_x)) * 4;
                const uint8_t* p10 = row1 + (p00 - row0);
                const uint8_t* p11 = row1 + (p01 - row0);
                const double w00 = row_w0 * (1.0 - wx);
                const double w01 = row_w0 * wx;
                const double w10 = row_w1 * (1.0 - wx);
                const double w11 = row_w1 * wx;
                for (int c = 0; c < 4; ++c) {
                    out[c] = to_byte(p00[c] * w00 + p01[c] * w01 + p10[c] * w10 + p11[c] * w11);
                }
            }
        }
    });
}

}

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_ui_components_ViewportRenderer_render(
        JNIEnv* env, jobject, jobject source_bitmap, jobject output_bitmap,
        jdouble left, jdouble top, jdouble scale) {
    const Pixels source = lock_pixels(env, source_bitmap);
    const Pixels output = lock_pixels(env, output_bitmap);
    if (scale < 1.0) {
        const viewport::MipChain chain{{{source.width, source.height, source.data}}, 1};
        viewport::render_mips(chain, source.width, source.height, output, left, top, scale);
    } else {
        viewport::render_nearest(
                static_cast<int32_t>(source.width), static_cast<int32_t>(source.height),
                output, left, top, scale, [=](int32_t x, int32_t y) {
                    uint32_t pixel;
                    memcpy(&pixel, source.data + static_cast<size_t>(y) * source.stride + x * 4, 4);
                    return pixel;
                });
    }
    AndroidBitmap_unlockPixels(env, output_bitmap);
    AndroidBitmap_unlockPixels(env, source_bitmap);
}
