#include "prism_tank_common.h"
#include "viewport_renderer.h"

namespace {

using prism::kTile;
using prism::Params;

constexpr uint32_t kTileShift = 9;
constexpr uint32_t kCachedTiles = 24;

struct Tile {
    uint8_t* pixels;
    uint64_t frame;
    bool dirty;
};

struct Renderer {
    Params params;
    viewport::MipChain mips;
    Tile* tiles;
    uint32_t columns;
    uint32_t tile_count;
    uint32_t cached;
    uint64_t frame;
    jlong version;
};

void clear_caches(Renderer& renderer) {
    viewport::free_mips(renderer.mips);
    for (uint32_t i = 0; i < renderer.tile_count; ++i) {
        free(renderer.tiles[i].pixels);
        renderer.tiles[i].pixels = nullptr;
    }
    renderer.cached = 0;
}

uint8_t* acquire_tile(Renderer& renderer) {
    if (renderer.cached >= kCachedTiles) {
        Tile* oldest = nullptr;
        for (uint32_t i = 0; i < renderer.tile_count; ++i) {
            Tile& tile = renderer.tiles[i];
            if (tile.pixels != nullptr && tile.frame != renderer.frame &&
                (oldest == nullptr || tile.frame < oldest->frame)) {
                oldest = &tile;
            }
        }
        if (oldest != nullptr) {
            uint8_t* pixels = oldest->pixels;
            oldest->pixels = nullptr;
            return pixels;
        }
    }
    ++renderer.cached;
    return static_cast<uint8_t*>(malloc(static_cast<size_t>(kTile) * kTile * 4));
}

void render_tiles(Renderer& renderer, const Pixels& source, const Pixels& output,
                  double left, double top, double scale) {
    const double step = 1.0 / scale;
    const auto width = static_cast<int32_t>(source.width);
    const auto height = static_cast<int32_t>(source.height);
    const int32_t x0 = std::max(0, static_cast<int32_t>(floor(left + 0.5 * step)) - 1);
    const int32_t y0 = std::max(0, static_cast<int32_t>(floor(top + 0.5 * step)) - 1);
    const int32_t x1 = std::min(
            width - 1, static_cast<int32_t>(floor(left + (output.width - 0.5) * step)) + 1);
    const int32_t y1 = std::min(
            height - 1, static_cast<int32_t>(floor(top + (output.height - 0.5) * step)) + 1);
    const Tile* tiles = renderer.tiles;
    const uint32_t columns = renderer.columns;

    if (x0 <= x1 && y0 <= y1) {
        const uint32_t tx0 = static_cast<uint32_t>(x0) >> kTileShift;
        const uint32_t ty0 = static_cast<uint32_t>(y0) >> kTileShift;
        const uint32_t span_x = (static_cast<uint32_t>(x1) >> kTileShift) - tx0 + 1;
        const uint32_t span_y = (static_cast<uint32_t>(y1) >> kTileShift) - ty0 + 1;
        const auto visible = [&](uint32_t index) -> Tile& {
            return renderer.tiles[(ty0 + index / span_x) * columns + tx0 + index % span_x];
        };

        ++renderer.frame;
        for (uint32_t i = 0; i < span_x * span_y; ++i) {
            Tile& tile = visible(i);
            if (tile.pixels != nullptr) tile.frame = renderer.frame;
        }
        uint32_t missing = 0;
        for (uint32_t i = 0; i < span_x * span_y; ++i) {
            Tile& tile = visible(i);
            if (tile.pixels != nullptr) continue;
            tile.pixels = acquire_tile(renderer);
            tile.frame = renderer.frame;
            tile.dirty = true;
            ++missing;
        }
        if (missing != 0) {
            parallel_rows(span_x * span_y, [&](uint32_t begin, uint32_t end) {
                uint8_t* scratch = nullptr;
                for (uint32_t i = begin; i < end; ++i) {
                    Tile& tile = visible(i);
                    if (!tile.dirty) continue;
                    tile.dirty = false;
                    if (scratch == nullptr) {
                        scratch = static_cast<uint8_t*>(
                                malloc(prism::scratch_size(renderer.params)));
                    }
                    const uint32_t x = (tx0 + i % span_x) * kTile;
                    const uint32_t y = (ty0 + i / span_x) * kTile;
                    prism::decode_region(
                            scratch, renderer.params, source, x, y,
                            std::min(kTile, source.width - x), std::min(kTile, source.height - y),
                            tile.pixels, static_cast<size_t>(kTile) * 4);
                }
                free(scratch);
            });
        }
    }

    viewport::render_nearest(width, height, output, left, top, scale, [=](int32_t x, int32_t y) {
        const uint8_t* tile =
                tiles[(static_cast<uint32_t>(y) >> kTileShift) * columns +
                      (static_cast<uint32_t>(x) >> kTileShift)].pixels;
        uint32_t pixel;
        memcpy(&pixel, tile + ((y & (kTile - 1)) * kTile + (x & (kTile - 1))) * 4, 4);
        return pixel;
    });
}

void build_mips(Renderer& renderer, const Pixels& source) {
    const Params& params = renderer.params;
    const uint32_t width = (source.width + 1) / 2;
    const uint32_t height = (source.height + 1) / 2;
    auto* base = static_cast<uint8_t*>(malloc(static_cast<size_t>(width) * height * 4));
    const bool diffuse = params.iterations > 0;
    const auto source_width = static_cast<int>(source.width);
    const auto source_height = static_cast<int>(source.height);

    parallel_rows(height, [=](uint32_t begin, uint32_t end) {
        for (uint32_t by = begin; by < end; ++by) {
            const int y0 = static_cast<int>(by * 2);
            const int y1 = std::min(source_height, y0 + 2);
            for (uint32_t bx = 0; bx < width; ++bx) {
                const int x0 = static_cast<int>(bx * 2);
                const int x1 = std::min(source_width, x0 + 2);
                const int32_t total = (y1 - y0) * (x1 - x0);
                int32_t sum[4] = {};
                int32_t count = 0;
                for (int y = y0; y < y1; ++y) {
                    for (int x = x0; x < x1; ++x) {
                        const uint8_t* in =
                                source.data + static_cast<size_t>(y) * source.stride + x * 4;
                        if (prism::kept(params, in)) {
                            for (int c = 0; c < 3; ++c) sum[c] += params.table[in[c]];
                            sum[3] += in[3];
                            ++count;
                        } else if (!diffuse) {
                            for (int c = 0; c < 4; ++c) sum[c] += params.fill[c];
                        }
                    }
                }
                uint8_t* out = base + (static_cast<size_t>(by) * width + bx) * 4;
                if (!diffuse) {
                    for (int c = 0; c < 4; ++c) {
                        out[c] = static_cast<uint8_t>((sum[c] + total / 2) / total);
                    }
                    continue;
                }
                memcpy(out, params.fill, 4);
                if (count > 0) {
                    for (int c = 0; c < 3; ++c) {
                        out[c] = static_cast<uint8_t>((sum[c] + count / 2) / count);
                    }
                    out[3] = static_cast<uint8_t>(
                            (sum[3] + params.fill[3] * (total - count) + total / 2) / total);
                    continue;
                }
                int64_t blend[3] = {};
                int32_t weight = 0;
                for (int i = 0; i < prism::kNeighborCount; ++i) {
                    const int nx = x0 + prism::kOffsetX[i];
                    const int ny = y0 + prism::kOffsetY[i];
                    if (nx < 0 || nx >= source_width || ny < 0 || ny >= source_height) continue;
                    const uint8_t* in =
                            source.data + static_cast<size_t>(ny) * source.stride + nx * 4;
                    if (!prism::kept(params, in)) continue;
                    for (int c = 0; c < 3; ++c) blend[c] += params.table[in[c]] * prism::kWeight[i];
                    weight += prism::kWeight[i];
                }
                if (weight > 0) {
                    for (int c = 0; c < 3; ++c) {
                        out[c] = static_cast<uint8_t>((blend[c] + (weight >> 1)) / weight);
                    }
                }
            }
        }
    });
    renderer.mips.levels[0] = {width, height, base};
    renderer.mips.count = 1;
    viewport::extend_mips(renderer.mips);
}

}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_createRenderer(
        JNIEnv*, jobject, jint width, jint height) {
    auto* renderer = static_cast<Renderer*>(calloc(1, sizeof(Renderer)));
    renderer->columns = (static_cast<uint32_t>(width) + kTile - 1) / kTile;
    renderer->tile_count =
            renderer->columns * ((static_cast<uint32_t>(height) + kTile - 1) / kTile);
    renderer->tiles = static_cast<Tile*>(calloc(renderer->tile_count, sizeof(Tile)));
    renderer->version = -1;
    return reinterpret_cast<jlong>(renderer);
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_destroyRenderer(
        JNIEnv*, jobject, jlong handle) {
    auto* renderer = reinterpret_cast<Renderer*>(handle);
    clear_caches(*renderer);
    free(renderer->tiles);
    free(renderer);
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_render(
        JNIEnv* env, jobject, jlong handle, jobject source_bitmap, jobject output_bitmap,
        jdouble left, jdouble top, jdouble scale, jlong version,
        jint lower, jint upper, jint fill, jint iterations, jbyteArray table) {
    Renderer& renderer = *reinterpret_cast<Renderer*>(handle);
    if (renderer.version != version) {
        renderer.version = version;
        prism::load_params(env, renderer.params, lower, upper, fill, iterations, table);
        clear_caches(renderer);
    }
    const Pixels source = lock_pixels(env, source_bitmap);
    const Pixels output = lock_pixels(env, output_bitmap);
    if (scale >= 1.0) {
        render_tiles(renderer, source, output, left, top, scale);
    } else {
        if (renderer.mips.count == 0) build_mips(renderer, source);
        viewport::render_mips(
                renderer.mips, source.width, source.height, output, left, top, scale);
    }
    AndroidBitmap_unlockPixels(env, output_bitmap);
    AndroidBitmap_unlockPixels(env, source_bitmap);
}
