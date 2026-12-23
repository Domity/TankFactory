#ifndef TANKFACTORY_VIEWPORT_RENDERER_H
#define TANKFACTORY_VIEWPORT_RENDERER_H

#include <cmath>

#include "common.h"

namespace viewport {

struct MipLevel {
    uint32_t width;
    uint32_t height;
    uint8_t* pixels;
};

struct MipChain {
    MipLevel levels[32];
    int count;
};

void free_mips(MipChain& chain);

void extend_mips(MipChain& chain);

void render_mips(const MipChain& chain, uint32_t source_width, uint32_t source_height,
                 const Pixels& output, double left, double top, double scale);

template <typename Fetch>
void render_nearest(int32_t source_width, int32_t source_height, const Pixels& output,
                    double left, double top, double scale, const Fetch& fetch) {
    const double step = 1.0 / scale;
    parallel_rows(output.height, [=](uint32_t begin, uint32_t end) {
        for (uint32_t oy = begin; oy < end; ++oy) {
            auto* out = reinterpret_cast<uint32_t*>(
                    output.data + static_cast<size_t>(oy) * output.stride);
            const auto y = static_cast<int32_t>(floor(top + (oy + 0.5) * step));
            if (y < 0 || y >= source_height) {
                memset(out, 0, static_cast<size_t>(output.width) * 4);
                continue;
            }
            double source_x = left + 0.5 * step;
            for (uint32_t ox = 0; ox < output.width; ++ox) {
                const auto x = static_cast<int32_t>(floor(source_x));
                source_x += step;
                out[ox] = x < 0 || x >= source_width ? 0 : fetch(x, y);
            }
        }
    });
}

}

#endif
