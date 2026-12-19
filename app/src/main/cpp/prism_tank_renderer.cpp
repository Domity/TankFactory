#include <jni.h>
#include <android/bitmap.h>
#include <algorithm>
#include <cmath>
#include <cstdlib>
#include <cstring>

#include "prism_tank_common.h"

namespace {

using prism::DecodeWorkspace;
using prism::kMaxThreads;
using prism::kTableSize;
using prism::resolve_thread_count;
using prism::run_rows;

constexpr int kLumaShift = 8;
constexpr uint16_t kLumaWeight[3] = {77, 150, 29};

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

constexpr uint32_t kTileCore = 512;
constexpr uint32_t kTileShift = 9;
constexpr uint32_t kTileMask = kTileCore - 1;
constexpr int kTileSlots = 24;
constexpr int kMaxMipLevels = 32;

struct MipLevel {
    uint32_t width;
    uint32_t height;
    uint8_t* pixels;
};

struct TileSlot {
    uint8_t* pixels;
    int32_t tile_x;
    int32_t tile_y;
    uint64_t last_used;
    bool valid;
};

struct RenderContext {
    uint32_t source_width;
    uint32_t source_height;
    int32_t grid_width;
    int32_t grid_height;
    int32_t* tile_grid;
    TileSlot slots[kTileSlots];
    uint64_t access_counter;

    DecodeWorkspace workspace;
    uint8_t* tile_scratch;
    size_t tile_scratch_capacity;

    MipLevel mips[kMaxMipLevels];
    int mip_count;
    bool mip_ready;

    bool has_params;
    int64_t param_version;
    uint16_t lower_threshold;
    uint16_t upper_threshold;
    uint8_t fill[4];
    int iterations;
};

inline int luma_of(const uint8_t* in) {
    return (kLumaWeight[0] * in[0] + kLumaWeight[1] * in[1] +
            kLumaWeight[2] * in[2]) >> kLumaShift;
}

inline uint8_t to_byte(double value) {
    if (value <= 0.0) return 0;
    if (value >= 255.0) return 255;
    return static_cast<uint8_t>(value + 0.5);
}

bool grow_bytes(uint8_t*& buffer, size_t& capacity, size_t needed) {
    if (needed <= capacity) return true;
    auto* next = static_cast<uint8_t*>(malloc(needed));
    if (next == nullptr) return false;
    free(buffer);
    buffer = next;
    capacity = needed;
    return true;
}

void clear_mip(RenderContext& ctx) {
    for (int i = 0; i < ctx.mip_count; ++i) {
        free(ctx.mips[i].pixels);
        ctx.mips[i] = MipLevel{0, 0, nullptr};
    }
    ctx.mip_count = 0;
    ctx.mip_ready = false;
}

void clear_tile_cache(RenderContext& ctx) {
    if (ctx.tile_grid != nullptr) {
        const size_t cells = static_cast<size_t>(ctx.grid_width) * ctx.grid_height;
        for (size_t i = 0; i < cells; ++i) ctx.tile_grid[i] = -1;
    }
    for (auto & slot : ctx.slots) {
        slot.valid = false;
        slot.tile_x = -1;
        slot.tile_y = -1;
        slot.last_used = 0;
    }
    ctx.access_counter = 0;
}

void destroy_context(RenderContext* ctx) {
    if (ctx == nullptr) return;
    clear_mip(*ctx);
    clear_tile_cache(*ctx);
    prism::destroy_workspace(ctx->workspace);
    free(ctx->tile_scratch);
    free(ctx->tile_grid);
    for (auto & slot : ctx->slots) free(slot.pixels);
    free(ctx);
}

bool ensure_grid(RenderContext& ctx, uint32_t source_width, uint32_t source_height) {
    if (ctx.source_width == source_width && ctx.source_height == source_height &&
        ctx.tile_grid != nullptr) return true;
    clear_mip(ctx);
    clear_tile_cache(ctx);
    free(ctx.tile_grid);
    ctx.tile_grid = nullptr;
    ctx.source_width = source_width;
    ctx.source_height = source_height;

    const auto grid_width = static_cast<int32_t>((source_width + kTileCore - 1) / kTileCore);
    const auto grid_height = static_cast<int32_t>((source_height + kTileCore - 1) / kTileCore);
    const size_t cells = static_cast<size_t>(grid_width) * grid_height;
    auto* grid = static_cast<int32_t*>(malloc(cells * sizeof(int32_t)));
    if (grid == nullptr) return false;
    for (size_t i = 0; i < cells; ++i) grid[i] = -1;
    ctx.grid_width = grid_width;
    ctx.grid_height = grid_height;
    ctx.tile_grid = grid;
    ctx.has_params = false;
    return true;
}

void apply_params(RenderContext& ctx, int64_t param_version,
                  uint16_t lower, uint16_t upper,
                  const uint8_t fill[4], int iterations) {
    if (ctx.has_params && ctx.param_version == param_version) return;
    ctx.has_params = true;
    ctx.param_version = param_version;
    ctx.lower_threshold = lower;
    ctx.upper_threshold = upper;
    for (int c = 0; c < 4; ++c) ctx.fill[c] = fill[c];
    ctx.iterations = iterations;
    clear_tile_cache(ctx);
    clear_mip(ctx);
}

bool ensure_tile(RenderContext& ctx, const uint8_t* source, size_t source_stride,
                 const uint8_t tables[3 * kTableSize], int32_t tile_x, int32_t tile_y) {
    const int32_t grid_index = tile_y * ctx.grid_width + tile_x;
    int32_t slot_index = ctx.tile_grid[grid_index];
    if (slot_index >= 0) {
        ctx.slots[slot_index].last_used = ++ctx.access_counter;
        return true;
    }

    int chosen = -1;
    for (int i = 0; i < kTileSlots; ++i) {
        if (!ctx.slots[i].valid) {
            chosen = i;
            break;
        }
    }
    if (chosen < 0) {
        uint64_t oldest = UINT64_MAX;
        for (int i = 0; i < kTileSlots; ++i) {
            if (ctx.slots[i].last_used < oldest) {
                oldest = ctx.slots[i].last_used;
                chosen = i;
            }
        }
        TileSlot& old = ctx.slots[chosen];
        if (old.tile_x >= 0 && old.tile_y >= 0) {
            ctx.tile_grid[old.tile_y * ctx.grid_width + old.tile_x] = -1;
        }
        old.valid = false;
    }

    TileSlot& slot = ctx.slots[chosen];
    if (slot.pixels == nullptr) {
        slot.pixels = static_cast<uint8_t*>(
                malloc(static_cast<size_t>(kTileCore) * kTileCore * 4));
        if (slot.pixels == nullptr) return false;
    }

    const uint32_t core_x = static_cast<uint32_t>(tile_x) * kTileCore;
    const uint32_t core_y = static_cast<uint32_t>(tile_y) * kTileCore;
    const uint32_t core_width = std::min(kTileCore, ctx.source_width - core_x);
    const uint32_t core_height = std::min(kTileCore, ctx.source_height - core_y);
    const uint32_t halo = prism::diffusion_halo(ctx.iterations);
    const uint32_t ex0 = core_x > halo ? core_x - halo : 0;
    const uint32_t ey0 = core_y > halo ? core_y - halo : 0;
    const uint32_t ex1 = std::min(ctx.source_width, core_x + core_width + halo);
    const uint32_t ey1 = std::min(ctx.source_height, core_y + core_height + halo);
    const uint32_t ew = ex1 - ex0;
    const uint32_t eh = ey1 - ey0;
    const size_t scratch_bytes = static_cast<size_t>(ew) * eh * 4;
    if (!grow_bytes(ctx.tile_scratch, ctx.tile_scratch_capacity, scratch_bytes)) return false;

    const uint8_t* tile_source =
            source + static_cast<size_t>(ey0) * source_stride + static_cast<size_t>(ex0) * 4;
    if (!prism::decode_block_ws(
            ctx.workspace, tile_source, source_stride,
            ctx.tile_scratch, static_cast<size_t>(ew) * 4, ew, eh,
            ctx.lower_threshold, ctx.upper_threshold, ctx.fill, ctx.iterations, tables)) {
        return false;
    }

    const size_t scratch_stride = static_cast<size_t>(ew) * 4;
    const size_t slot_stride = static_cast<size_t>(kTileCore) * 4;
    for (uint32_t row = 0; row < core_height; ++row) {
        const uint8_t* src = ctx.tile_scratch +
                static_cast<size_t>(core_y - ey0 + row) * scratch_stride +
                static_cast<size_t>(core_x - ex0) * 4;
        uint8_t* dst = slot.pixels + static_cast<size_t>(row) * slot_stride;
        memcpy(dst, src, static_cast<size_t>(core_width) * 4);
    }
    slot.tile_x = tile_x;
    slot.tile_y = tile_y;
    slot.valid = true;
    slot.last_used = ++ctx.access_counter;
    ctx.tile_grid[grid_index] = chosen;
    return true;
}

struct TileRenderTask {
    const RenderContext* ctx;
    uint8_t* output;
    size_t output_stride;
    uint32_t output_width;
    uint32_t source_width;
    uint32_t source_height;
    double left;
    double top;
    double inv_scale;
    uint32_t start_row;
    uint32_t end_row;
};

void* tile_render_worker(void* arg) {
    const auto* task = static_cast<const TileRenderTask*>(arg);
    const RenderContext& ctx = *task->ctx;
    for (uint32_t oy = task->start_row; oy < task->end_row; ++oy) {
        uint8_t* out_row = task->output + static_cast<size_t>(oy) * task->output_stride;
        const double sy = task->top + (static_cast<double>(oy) + 0.5) * task->inv_scale;
        const auto iy = static_cast<int32_t>(floor(sy));
        if (iy < 0 || static_cast<uint32_t>(iy) >= task->source_height) {
            memset(out_row, 0, static_cast<size_t>(task->output_width) * 4);
            continue;
        }
        const uint32_t ty = static_cast<uint32_t>(iy) >> kTileShift;
        const int32_t* grid_row = ctx.tile_grid + static_cast<size_t>(ty) * ctx.grid_width;
        const uint32_t row_offset = (static_cast<uint32_t>(iy) & kTileMask) * kTileCore;
        double source_x = task->left + 0.5 * task->inv_scale;
        for (uint32_t ox = 0; ox < task->output_width; ++ox) {
            uint8_t* out = out_row + static_cast<size_t>(ox) * 4;
            const auto ix = static_cast<int32_t>(floor(source_x));
            source_x += task->inv_scale;
            if (ix < 0 || static_cast<uint32_t>(ix) >= task->source_width) {
                out[0] = out[1] = out[2] = out[3] = 0;
                continue;
            }
            const uint32_t tx = static_cast<uint32_t>(ix) >> kTileShift;
            const int32_t slot_index = grid_row[tx];
            if (slot_index < 0) {
                out[0] = out[1] = out[2] = out[3] = 0;
                continue;
            }
            const uint8_t* tile = ctx.slots[slot_index].pixels;
            const uint32_t column_offset = static_cast<uint32_t>(ix) & kTileMask;
            const uint8_t* pixel = tile +
                    (static_cast<size_t>(row_offset) + column_offset) * 4;
            memcpy(out, pixel, 4);
        }
    }
    return nullptr;
}

bool render_tiles(RenderContext& ctx, const uint8_t* source, size_t source_stride,
                  uint8_t* output, size_t output_stride,
                  uint32_t output_width, uint32_t output_height,
                  double left, double top, double scale,
                  const uint8_t tables[3 * kTableSize]) {
    const double inv_scale = 1.0 / scale;
    const double first_sx = left + 0.5 * inv_scale;
    const double last_sx = left + (static_cast<double>(output_width) - 0.5) * inv_scale;
    const double first_sy = top + 0.5 * inv_scale;
    const double last_sy = top + (static_cast<double>(output_height) - 0.5) * inv_scale;

    auto min_ix = static_cast<int32_t>(floor(first_sx));
    auto max_ix = static_cast<int32_t>(floor(last_sx));
    auto min_iy = static_cast<int32_t>(floor(first_sy));
    auto max_iy = static_cast<int32_t>(floor(last_sy));
    if (max_ix < 0 || static_cast<uint32_t>(min_ix) >= ctx.source_width ||
        max_iy < 0 || static_cast<uint32_t>(min_iy) >= ctx.source_height) {
        for (uint32_t y = 0; y < output_height; ++y) {
            memset(output + static_cast<size_t>(y) * output_stride, 0,
                   static_cast<size_t>(output_width) * 4);
        }
        return true;
    }
    if (min_ix < 0) min_ix = 0;
    if (min_iy < 0) min_iy = 0;
    if (static_cast<uint32_t>(max_ix) >= ctx.source_width) max_ix = ctx.source_width - 1;
    if (static_cast<uint32_t>(max_iy) >= ctx.source_height) max_iy = ctx.source_height - 1;

    const int32_t tx0 = min_ix >> kTileShift;
    const int32_t tx1 = max_ix >> kTileShift;
    const int32_t ty0 = min_iy >> kTileShift;
    const int32_t ty1 = max_iy >> kTileShift;
    const int32_t tile_count = (tx1 - tx0 + 1) * (ty1 - ty0 + 1);
    if (tile_count > kTileSlots) return false;

    for (int32_t ty = ty0; ty <= ty1; ++ty) {
        const int32_t* grid_row = ctx.tile_grid +
                static_cast<size_t>(ty) * ctx.grid_width;
        for (int32_t tx = tx0; tx <= tx1; ++tx) {
            const int32_t slot_index = grid_row[tx];
            if (slot_index >= 0) {
                ctx.slots[slot_index].last_used = ++ctx.access_counter;
            }
        }
    }
    for (int32_t ty = ty0; ty <= ty1; ++ty) {
        for (int32_t tx = tx0; tx <= tx1; ++tx) {
            if (!ensure_tile(ctx, source, source_stride, tables, tx, ty)) return false;
        }
    }

    const int thread_count = resolve_thread_count(output_height);
    TileRenderTask tasks[kMaxThreads];
    for (int i = 0; i < thread_count; ++i) {
        TileRenderTask& task = tasks[i];
        task.ctx = &ctx;
        task.output = output;
        task.output_stride = output_stride;
        task.output_width = output_width;
        task.source_width = ctx.source_width;
        task.source_height = ctx.source_height;
        task.left = left;
        task.top = top;
        task.inv_scale = inv_scale;
    }
    run_rows<TileRenderTask, tile_render_worker>(tasks, output_height, thread_count);
    return true;
}

struct BaseLevelTask {
    const uint8_t* source;
    size_t source_stride;
    uint32_t source_width;
    uint32_t source_height;
    uint8_t* destination;
    uint32_t destination_width;
    uint16_t lower_threshold;
    uint16_t upper_threshold;
    const uint8_t* tables[3];
    uint8_t fill[4];
    bool diffuse;
    uint32_t start_row;
    uint32_t end_row;
};

void* base_level_worker(void* arg) {
    const auto* task = static_cast<const BaseLevelTask*>(arg);
    for (uint32_t by = task->start_row; by < task->end_row; ++by) {
        const uint32_t y0 = by * 2;
        const uint32_t y1 = std::min(task->source_height, y0 + 2);
        for (uint32_t bx = 0; bx < task->destination_width; ++bx) {
            const uint32_t x0 = bx * 2;
            const uint32_t x1 = std::min(task->source_width, x0 + 2);
            int32_t sum_r = 0, sum_g = 0, sum_b = 0, sum_a = 0;
            int32_t total = 0, kept = 0;
            for (uint32_t y = y0; y < y1; ++y) {
                const uint8_t* row = task->source + static_cast<size_t>(y) * task->source_stride;
                for (uint32_t x = x0; x < x1; ++x) {
                    const uint8_t* in = row + static_cast<size_t>(x) * 4;
                    const int gray = luma_of(in);
                    ++total;
                    if (gray >= task->lower_threshold && gray <= task->upper_threshold) {
                        sum_r += task->tables[0][in[0]];
                        sum_g += task->tables[1][in[1]];
                        sum_b += task->tables[2][in[2]];
                        sum_a += in[3];
                        ++kept;
                    } else if (!task->diffuse) {
                        sum_r += task->fill[0];
                        sum_g += task->fill[1];
                        sum_b += task->fill[2];
                        sum_a += task->fill[3];
                    }
                }
            }
            uint8_t* out = task->destination +
                    (static_cast<size_t>(by) * task->destination_width + bx) * 4;
            if (task->diffuse) {
                if (kept > 0) {
                    out[0] = static_cast<uint8_t>((sum_r + kept / 2) / kept);
                    out[1] = static_cast<uint8_t>((sum_g + kept / 2) / kept);
                    out[2] = static_cast<uint8_t>((sum_b + kept / 2) / kept);
                    const int32_t hole = total - kept;
                    out[3] = static_cast<uint8_t>(
                            (sum_a + task->fill[3] * hole + total / 2) / total);
                } else {
                    int cx = static_cast<int>(x0);
                    int cy = static_cast<int>(y0);
                    if (cx >= static_cast<int>(task->source_width)) {
                        cx = static_cast<int>(task->source_width) - 1;
                    }
                    if (cy >= static_cast<int>(task->source_height)) {
                        cy = static_cast<int>(task->source_height) - 1;
                    }
                    int64_t neighbor_r = 0, neighbor_g = 0, neighbor_b = 0;
                    int32_t neighbor_weight = 0;
                    for (int i = 0; i < kNeighborCount; ++i) {
                        const int nx = cx + kOffsetX[i];
                        const int ny = cy + kOffsetY[i];
                        if (nx < 0 || nx >= static_cast<int>(task->source_width) ||
                            ny < 0 || ny >= static_cast<int>(task->source_height)) continue;
                        const uint8_t* in = task->source +
                                static_cast<size_t>(ny) * task->source_stride +
                                static_cast<size_t>(nx) * 4;
                        const int gray = luma_of(in);
                        if (gray < task->lower_threshold || gray > task->upper_threshold) continue;
                        const int32_t weight = kWeight[i];
                        neighbor_r += task->tables[0][in[0]] * weight;
                        neighbor_g += task->tables[1][in[1]] * weight;
                        neighbor_b += task->tables[2][in[2]] * weight;
                        neighbor_weight += weight;
                    }
                    if (neighbor_weight > 0) {
                        const int32_t half = neighbor_weight >> 1;
                        out[0] = static_cast<uint8_t>((neighbor_r + half) / neighbor_weight);
                        out[1] = static_cast<uint8_t>((neighbor_g + half) / neighbor_weight);
                        out[2] = static_cast<uint8_t>((neighbor_b + half) / neighbor_weight);
                        out[3] = task->fill[3];
                    } else {
                        memcpy(out, task->fill, 4);
                    }
                }
            } else {
                out[0] = static_cast<uint8_t>((sum_r + total / 2) / total);
                out[1] = static_cast<uint8_t>((sum_g + total / 2) / total);
                out[2] = static_cast<uint8_t>((sum_b + total / 2) / total);
                out[3] = static_cast<uint8_t>((sum_a + total / 2) / total);
            }
        }
    }
    return nullptr;
}

struct MipDownTask {
    const uint8_t* source;
    uint32_t source_width;
    uint32_t source_height;
    uint8_t* destination;
    uint32_t destination_width;
    uint32_t start_row;
    uint32_t end_row;
};

void* mip_down_worker(void* arg) {
    const auto* task = static_cast<const MipDownTask*>(arg);
    for (uint32_t dy = task->start_row; dy < task->end_row; ++dy) {
        const uint32_t y0 = dy * 2;
        const uint32_t y1 = std::min(task->source_height, y0 + 2);
        for (uint32_t dx = 0; dx < task->destination_width; ++dx) {
            const uint32_t x0 = dx * 2;
            const uint32_t x1 = std::min(task->source_width, x0 + 2);
            int32_t sum_r = 0, sum_g = 0, sum_b = 0, sum_a = 0, count = 0;
            for (uint32_t y = y0; y < y1; ++y) {
                const uint8_t* row = task->source +
                        (static_cast<size_t>(y) * task->source_width + x0) * 4;
                for (uint32_t x = x0; x < x1; ++x) {
                    const uint8_t* in = row + static_cast<size_t>(x - x0) * 4;
                    sum_r += in[0];
                    sum_g += in[1];
                    sum_b += in[2];
                    sum_a += in[3];
                    ++count;
                }
            }
            uint8_t* out = task->destination +
                    (static_cast<size_t>(dy) * task->destination_width + dx) * 4;
            const int32_t half = count >> 1;
            out[0] = static_cast<uint8_t>((sum_r + half) / count);
            out[1] = static_cast<uint8_t>((sum_g + half) / count);
            out[2] = static_cast<uint8_t>((sum_b + half) / count);
            out[3] = static_cast<uint8_t>((sum_a + half) / count);
        }
    }
    return nullptr;
}

bool build_mip(RenderContext& ctx, const uint8_t* source, size_t source_stride,
               const uint8_t tables[3 * kTableSize]) {
    clear_mip(ctx);
    const uint32_t base_width = std::max(1u, (ctx.source_width + 1u) / 2u);
    const uint32_t base_height = std::max(1u, (ctx.source_height + 1u) / 2u);
    auto* base = static_cast<uint8_t*>(
            malloc(static_cast<size_t>(base_width) * base_height * 4));
    if (base == nullptr) return false;

    const bool diffuse = ctx.iterations > 0;
    const int base_threads = resolve_thread_count(base_height);
    BaseLevelTask base_tasks[kMaxThreads];
    for (int i = 0; i < base_threads; ++i) {
        BaseLevelTask& task = base_tasks[i];
        task.source = source;
        task.source_stride = source_stride;
        task.source_width = ctx.source_width;
        task.source_height = ctx.source_height;
        task.destination = base;
        task.destination_width = base_width;
        task.lower_threshold = ctx.lower_threshold;
        task.upper_threshold = ctx.upper_threshold;
        task.tables[0] = tables;
        task.tables[1] = tables + kTableSize;
        task.tables[2] = tables + 2 * kTableSize;
        for (int c = 0; c < 4; ++c) task.fill[c] = ctx.fill[c];
        task.diffuse = diffuse;
    }
    run_rows<BaseLevelTask, base_level_worker>(base_tasks, base_height, base_threads);
    ctx.mips[0] = MipLevel{base_width, base_height, base};
    ctx.mip_count = 1;

    while (ctx.mip_count < kMaxMipLevels) {
        const MipLevel& previous = ctx.mips[ctx.mip_count - 1];
        if (previous.width <= 1 && previous.height <= 1) break;
        const uint32_t next_width = std::max(1u, (previous.width + 1u) / 2u);
        const uint32_t next_height = std::max(1u, (previous.height + 1u) / 2u);
        if (next_width == previous.width && next_height == previous.height) break;
        auto* next = static_cast<uint8_t*>(
                malloc(static_cast<size_t>(next_width) * next_height * 4));
        if (next == nullptr) {
            clear_mip(ctx);
            return false;
        }
        const int threads = resolve_thread_count(next_height);
        MipDownTask tasks[kMaxThreads];
        for (int i = 0; i < threads; ++i) {
            MipDownTask& task = tasks[i];
            task.source = previous.pixels;
            task.source_width = previous.width;
            task.source_height = previous.height;
            task.destination = next;
            task.destination_width = next_width;
        }
        run_rows<MipDownTask, mip_down_worker>(tasks, next_height, threads);
        ctx.mips[ctx.mip_count++] = MipLevel{next_width, next_height, next};
    }
    ctx.mip_ready = true;
    return true;
}

struct MipRenderTask {
    const MipLevel* level;
    uint8_t* output;
    size_t output_stride;
    uint32_t output_width;
    uint32_t source_width;
    uint32_t source_height;
    double left;
    double top;
    double inv_scale;
    double scale_x;
    double scale_y;
    uint32_t start_row;
    uint32_t end_row;
};

void* mip_render_worker(void* arg) {
    const auto* task = static_cast<const MipRenderTask*>(arg);
    const MipLevel& level = *task->level;
    const int32_t max_x = static_cast<int32_t>(level.width) - 1;
    const int32_t max_y = static_cast<int32_t>(level.height) - 1;

    for (uint32_t oy = task->start_row; oy < task->end_row; ++oy) {
        uint8_t* out_row = task->output + static_cast<size_t>(oy) * task->output_stride;
        const double sy0 = task->top + static_cast<double>(oy) * task->inv_scale;
        const double sy1 = sy0 + task->inv_scale;
        if (sy1 <= 0.0 || sy0 >= task->source_height) {
            memset(out_row, 0, static_cast<size_t>(task->output_width) * 4);
            continue;
        }
        double sy = sy0 + 0.5 * task->inv_scale;
        if (sy < 0.0) sy = 0.0;
        if (sy >= task->source_height) sy = task->source_height - 1e-6;

        const double fy = sy * task->scale_y - 0.5;
        const auto y0 = static_cast<int32_t>(floor(fy));
        const auto wy = static_cast<float>(fy - y0);
        const int32_t cy0 = std::clamp(y0, 0, max_y);
        const int32_t cy1 = std::clamp(y0 + 1, 0, max_y);
        const uint8_t* row0 = level.pixels +
                (static_cast<size_t>(cy0) * level.width) * 4;
        const uint8_t* row1 = level.pixels +
                (static_cast<size_t>(cy1) * level.width) * 4;
        const double row_w0 = 1.0 - wy;
        const double row_w1 = wy;

        double sx = task->left;
        for (uint32_t ox = 0; ox < task->output_width; ++ox) {
            uint8_t* out = out_row + static_cast<size_t>(ox) * 4;
            const double sx_end = sx + task->inv_scale;
            if (sx_end <= 0.0 || sx >= task->source_width) {
                out[0] = out[1] = out[2] = out[3] = 0;
                sx = sx_end;
                continue;
            }
            double center = sx + 0.5 * task->inv_scale;
            if (center < 0.0) center = 0.0;
            if (center >= task->source_width) center = task->source_width - 1e-6;
            sx = sx_end;

            const double fx = center * task->scale_x - 0.5;
            const auto x0 = static_cast<int32_t>(floor(fx));
            const double wx = fx - x0;
            const int32_t cx0 = std::clamp(x0, 0, max_x);
            const int32_t cx1 = std::clamp(x0 + 1, 0, max_x);
            const double col_w0 = 1.0 - wx;
            const double col_w1 = wx;
            const double w00 = row_w0 * col_w0;
            const double w01 = row_w0 * col_w1;
            const double w10 = row_w1 * col_w0;
            const double w11 = row_w1 * col_w1;

            const uint8_t* p00 = row0 + static_cast<size_t>(cx0) * 4;
            const uint8_t* p01 = row0 + static_cast<size_t>(cx1) * 4;
            const uint8_t* p10 = row1 + static_cast<size_t>(cx0) * 4;
            const uint8_t* p11 = row1 + static_cast<size_t>(cx1) * 4;
            for (int c = 0; c < 4; ++c) {
                const double value = p00[c] * w00 + p01[c] * w01 +
                                     p10[c] * w10 + p11[c] * w11;
                out[c] = to_byte(value);
            }
        }
    }
    return nullptr;
}

bool render_mip(RenderContext& ctx, const uint8_t* source, size_t source_stride,
                uint8_t* output, size_t output_stride,
                uint32_t output_width, uint32_t output_height,
                double left, double top, double scale,
                const uint8_t tables[3 * kTableSize]) {
    if (!ctx.mip_ready) {
        if (!build_mip(ctx, source, source_stride, tables)) return false;
    }
    int level_index = 0;
    while (level_index < ctx.mip_count - 1) {
        const MipLevel& level = ctx.mips[level_index];
        const double block_x = static_cast<double>(ctx.source_width) / level.width;
        const double block_y = static_cast<double>(ctx.source_height) / level.height;
        const double block = block_x > block_y ? block_x : block_y;
        if (block * scale >= 1.0) break;
        ++level_index;
    }
    const MipLevel& level = ctx.mips[level_index];
    const int thread_count = resolve_thread_count(output_height);
    MipRenderTask tasks[kMaxThreads];
    for (int i = 0; i < thread_count; ++i) {
        MipRenderTask& task = tasks[i];
        task.level = &level;
        task.output = output;
        task.output_stride = output_stride;
        task.output_width = output_width;
        task.source_width = ctx.source_width;
        task.source_height = ctx.source_height;
        task.left = left;
        task.top = top;
        task.inv_scale = 1.0 / scale;
        task.scale_x = static_cast<double>(level.width) / ctx.source_width;
        task.scale_y = static_cast<double>(level.height) / ctx.source_height;
    }
    run_rows<MipRenderTask, mip_render_worker>(tasks, output_height, thread_count);
    return true;
}

bool render_viewport(RenderContext& ctx, const uint8_t* source, size_t source_stride,
                     uint8_t* output, size_t output_stride,
                     uint32_t output_width, uint32_t output_height,
                     double left, double top, double scale,
                     const uint8_t tables[3 * kTableSize]) {
    if (output_width == 0 || output_height == 0) return false;
    if (scale <= 0.0 || !std::isfinite(scale) ||
        !std::isfinite(left) || !std::isfinite(top)) return false;
    if (scale >= 1.0) {
        return render_tiles(ctx, source, source_stride, output, output_stride,
                            output_width, output_height, left, top, scale, tables);
    }
    return render_mip(ctx, source, source_stride, output, output_stride,
                      output_width, output_height, left, top, scale, tables);
}

void release_bitmaps(JNIEnv* env, jobject source, jobject output) {
    if (output != nullptr) AndroidBitmap_unlockPixels(env, output);
    if (source != nullptr) AndroidBitmap_unlockPixels(env, source);
}

}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_createRenderContextNative(
        JNIEnv*, jobject) {
    auto* ctx = static_cast<RenderContext*>(calloc(1, sizeof(RenderContext)));
    if (ctx == nullptr) return 0;
    ctx->grid_width = 0;
    ctx->grid_height = 0;
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_destroyRenderContextNative(
        JNIEnv*, jobject, jlong context_handle) {
    if (context_handle == 0) return;
    destroy_context(reinterpret_cast<RenderContext*>(context_handle));
}

extern "C" JNIEXPORT jboolean JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_renderViewportNative(
        JNIEnv* env, jobject,
        jobject source_bitmap, jobject output_bitmap,
        jlong context_handle, jlong param_version,
        jdouble left, jdouble top, jdouble scale,
        jint lower_threshold, jint upper_threshold,
        jint fill_r, jint fill_g, jint fill_b, jint fill_a,
        jint iterations,
        jbyteArray channel_tables) {

    if (context_handle == 0) return JNI_FALSE;
    if (env->GetArrayLength(channel_tables) < 3 * kTableSize) return JNI_FALSE;

    AndroidBitmapInfo src_info, out_info;
    if (AndroidBitmap_getInfo(env, source_bitmap, &src_info) < 0) return JNI_FALSE;
    if (AndroidBitmap_getInfo(env, output_bitmap, &out_info) < 0) return JNI_FALSE;
    if (src_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        out_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return JNI_FALSE;
    if (src_info.width == 0 || src_info.height == 0 ||
        out_info.width == 0 || out_info.height == 0) return JNI_FALSE;

    auto* ctx = reinterpret_cast<RenderContext*>(context_handle);
    if (!ensure_grid(*ctx, src_info.width, src_info.height)) return JNI_FALSE;
    const uint8_t fill[4] = {
            static_cast<uint8_t>(fill_r), static_cast<uint8_t>(fill_g),
            static_cast<uint8_t>(fill_b), static_cast<uint8_t>(fill_a)};
    apply_params(*ctx, param_version,
                 static_cast<uint16_t>(lower_threshold), static_cast<uint16_t>(upper_threshold),
                 fill, iterations);

    void* src_pixels = nullptr;
    void* out_pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, source_bitmap, &src_pixels) < 0) return JNI_FALSE;
    if (AndroidBitmap_lockPixels(env, output_bitmap, &out_pixels) < 0) {
        AndroidBitmap_unlockPixels(env, source_bitmap);
        return JNI_FALSE;
    }

    uint8_t tables[3 * kTableSize];
    env->GetByteArrayRegion(channel_tables, 0, 3 * kTableSize,
                            reinterpret_cast<jbyte*>(tables));
    const bool ok = render_viewport(
            *ctx, static_cast<const uint8_t*>(src_pixels), src_info.stride,
            static_cast<uint8_t*>(out_pixels), out_info.stride,
            out_info.width, out_info.height,
            left, top, scale, tables);
    release_bitmaps(env, source_bitmap, output_bitmap);
    return ok ? JNI_TRUE : JNI_FALSE;
}
