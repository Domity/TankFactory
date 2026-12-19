#include <jni.h>
#include <android/bitmap.h>
#include <arm_neon.h>
#include <algorithm>
#include <cstdlib>
#include <cstring>

#include "prism_tank_common.h"

namespace {

using prism::ChannelTable;
using prism::DecodeWorkspace;
using prism::kMaxThreads;
using prism::kTableSize;
using prism::load_channel_table;
using prism::lookup;
using prism::resolve_thread_count;
using prism::run_rows;

constexpr int kLumaShift = 8;
constexpr uint16_t kLumaWeight[3] = {77, 150, 29};
constexpr uint32_t kDecodeTile = 768;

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

__attribute__((always_inline))
inline uint16x8x2_t luma_sixteen(uint8x16_t r, uint8x16_t g, uint8x16_t b) {
    const uint16x8_t r_low = vmulq_n_u16(vmovl_u8(vget_low_u8(r)), kLumaWeight[0]);
    const uint16x8_t g_low = vmulq_n_u16(vmovl_u8(vget_low_u8(g)), kLumaWeight[1]);
    const uint16x8_t b_low = vmulq_n_u16(vmovl_u8(vget_low_u8(b)), kLumaWeight[2]);
    const uint16x8_t r_high = vmulq_n_u16(vmovl_u8(vget_high_u8(r)), kLumaWeight[0]);
    const uint16x8_t g_high = vmulq_n_u16(vmovl_u8(vget_high_u8(g)), kLumaWeight[1]);
    const uint16x8_t b_high = vmulq_n_u16(vmovl_u8(vget_high_u8(b)), kLumaWeight[2]);
    const uint16x8x2_t result{
            vshrq_n_u16(vaddq_u16(vaddq_u16(r_low, g_low), b_low), kLumaShift),
            vshrq_n_u16(vaddq_u16(vaddq_u16(r_high, g_high), b_high), kLumaShift)};
    return result;
}

struct ExpandTask {
    const uint8_t* source;
    size_t source_stride;
    uint8_t* output;
    size_t output_stride;
    uint8_t* hole_mask;
    [[maybe_unused]] uint8_t* active_rows;
    uint32_t width;
    uint32_t start_row;
    uint32_t end_row;
    uint16_t lower_threshold;
    uint16_t upper_threshold;
    const uint8_t* flat_tables[3];
    ChannelTable tables[3];
    uint8_t fill[4];
};

void* expand_worker(void* arg) {
    const auto* task = static_cast<const ExpandTask*>(arg);
    const uint16x8_t lower = vdupq_n_u16(task->lower_threshold);
    const uint16x8_t upper = vdupq_n_u16(task->upper_threshold);
    const uint8x16x4_t fill{
            vdupq_n_u8(task->fill[0]), vdupq_n_u8(task->fill[1]),
            vdupq_n_u8(task->fill[2]), vdupq_n_u8(task->fill[3])};

    for (uint32_t y = task->start_row; y < task->end_row; ++y) {
        const uint8_t* src = task->source + static_cast<size_t>(y) * task->source_stride;
        uint8_t* dst = task->output + static_cast<size_t>(y) * task->output_stride;
        uint8_t* mask_row = task->hole_mask + static_cast<size_t>(y) * task->width;
        uint32_t holes = 0;

        uint32_t x = 0;
        for (; x + 16 <= task->width; x += 16) {
            const uint8x16x4_t pixels = vld4q_u8(src + x * 4);

            const uint16x8x2_t gray = luma_sixteen(pixels.val[0], pixels.val[1], pixels.val[2]);
            const uint16x8_t keep_low = vandq_u16(vcgeq_u16(gray.val[0], lower), vcleq_u16(gray.val[0], upper));
            const uint16x8_t keep_high = vandq_u16(vcgeq_u16(gray.val[1], lower), vcleq_u16(gray.val[1], upper));
            const uint8x16_t keep = vcombine_u8(vmovn_u16(keep_low), vmovn_u16(keep_high));

            const uint8x16x4_t mapped{
                    lookup(task->tables[0], pixels.val[0]),
                    lookup(task->tables[1], pixels.val[1]),
                    lookup(task->tables[2], pixels.val[2]),
                    pixels.val[3]};

            const uint8x16x4_t result{
                    vbslq_u8(keep, mapped.val[0], fill.val[0]),
                    vbslq_u8(keep, mapped.val[1], fill.val[1]),
                    vbslq_u8(keep, mapped.val[2], fill.val[2]),
                    vbslq_u8(keep, mapped.val[3], fill.val[3])};
            vst4q_u8(dst + x * 4, result);

            const uint8x16_t hole = vshrq_n_u8(vmvnq_u8(keep), 7);
            vst1q_u8(mask_row + x, hole);
            holes += static_cast<uint32_t>(vmaxvq_u8(hole));
        }

        for (; x < task->width; ++x) {
            const uint8_t* in = src + x * 4;
            const int gray = (kLumaWeight[0] * in[0] + kLumaWeight[1] * in[1] +
                              kLumaWeight[2] * in[2]) >> kLumaShift;
            uint8_t* out = dst + x * 4;
            if (gray >= task->lower_threshold && gray <= task->upper_threshold) {
                out[0] = task->flat_tables[0][in[0]];
                out[1] = task->flat_tables[1][in[1]];
                out[2] = task->flat_tables[2][in[2]];
                out[3] = in[3];
                mask_row[x] = 0;
            } else {
                memcpy(out, task->fill, 4);
                mask_row[x] = 1;
                holes = 1;
            }
        }
        task->active_rows[y] = static_cast<uint8_t>(holes != 0);
    }
    return nullptr;
}

struct FillTask {
    const uint8_t* input;
    uint8_t* output;
    const uint8_t* hole_mask;
    uint8_t* next_mask;
    const uint8_t* active_rows;
    uint8_t* next_active_rows;
    uint32_t width;
    uint32_t height;
    size_t stride;
    uint32_t start_row;
    uint32_t end_row;
};

void* fill_worker(void* arg) {
    const auto* task = static_cast<const FillTask*>(arg);
    const int w = static_cast<int>(task->width);
    const int h = static_cast<int>(task->height);
    const size_t stride = task->stride;

    for (uint32_t y = task->start_row; y < task->end_row; ++y) {
        if (task->active_rows[y] == 0) {
            task->next_active_rows[y] = 0;
            memset(task->next_mask + static_cast<size_t>(y) * task->width, 0, task->width);
            continue;
        }

        const size_t row = static_cast<size_t>(y) * stride;
        const size_t mask_row = static_cast<size_t>(y) * w;
        uint8_t* next_row = task->next_mask + mask_row;
        uint32_t remaining = 0;

        for (uint32_t x = 0; x < task->width; ++x) {
            const size_t index = row + static_cast<size_t>(x) * 4;
            const uint8_t* in = task->input + index;
            uint8_t* out = task->output + index;

            if (task->hole_mask[mask_row + x] == 0) {
                memcpy(out, in, 4);
                next_row[x] = 0;
                continue;
            }

            int32_t sum_r = 0, sum_g = 0, sum_b = 0, total_weight = 0;
            const int cx = static_cast<int>(x);
            const int cy = static_cast<int>(y);
            for (int i = 0; i < kNeighborCount; ++i) {
                const int nx = cx + kOffsetX[i];
                const int ny = cy + kOffsetY[i];
                if (nx < 0 || nx >= w || ny < 0 || ny >= h) continue;
                const size_t neighbor_mask = static_cast<size_t>(ny) * w + nx;
                if (task->hole_mask[neighbor_mask] != 0) continue;
                const size_t neighbor = static_cast<size_t>(ny) * stride + static_cast<size_t>(nx) * 4;
                const int32_t weight = kWeight[i];
                sum_r += task->input[neighbor] * weight;
                sum_g += task->input[neighbor + 1] * weight;
                sum_b += task->input[neighbor + 2] * weight;
                total_weight += weight;
            }

            if (total_weight == 0) {
                memcpy(out, in, 4);
                next_row[x] = 1;
                ++remaining;
                continue;
            }
            const int32_t half = total_weight >> 1;
            out[0] = static_cast<uint8_t>((sum_r + half) / total_weight);
            out[1] = static_cast<uint8_t>((sum_g + half) / total_weight);
            out[2] = static_cast<uint8_t>((sum_b + half) / total_weight);
            out[3] = in[3];
            next_row[x] = 0;
        }
        task->next_active_rows[y] = static_cast<uint8_t>(remaining != 0);
    }
    return nullptr;
}

inline bool any_active(const uint8_t* rows, uint32_t height) {
    for (uint32_t y = 0; y < height; ++y) {
        if (rows[y] != 0) return true;
    }
    return false;
}

bool decode_bitmap_tiled(const uint8_t* source, size_t source_stride,
                         uint8_t* output, size_t output_stride,
                         uint32_t width, uint32_t height,
                         uint16_t lower_threshold, uint16_t upper_threshold,
                         const uint8_t fill[4], int iterations,
                         const uint8_t tables[3 * kTableSize]) {
    const uint32_t halo = prism::diffusion_halo(iterations);
    DecodeWorkspace workspace{};
    bool ok = true;
    for (uint32_t ty = 0; ty < height && ok; ty += kDecodeTile) {
        const uint32_t ty_end = std::min(height, ty + kDecodeTile);
        for (uint32_t tx = 0; tx < width && ok; tx += kDecodeTile) {
            const uint32_t tx_end = std::min(width, tx + kDecodeTile);
            const uint32_t ex0 = tx > halo ? tx - halo : 0;
            const uint32_t ey0 = ty > halo ? ty - halo : 0;
            const uint32_t ex1 = std::min(width, tx_end + halo);
            const uint32_t ey1 = std::min(height, ty_end + halo);
            const uint32_t ew = ex1 - ex0;
            const uint32_t eh = ey1 - ey0;

            auto* tile = static_cast<uint8_t*>(malloc(static_cast<size_t>(ew) * eh * 4));
            if (tile == nullptr) {
                ok = false;
                break;
            }

            const uint8_t* tile_source =
                    source + static_cast<size_t>(ey0) * source_stride + static_cast<size_t>(ex0) * 4;
            ok = prism::decode_block_ws(
                    workspace, tile_source, source_stride, tile, static_cast<size_t>(ew) * 4,
                    ew, eh, lower_threshold, upper_threshold, fill, iterations, tables);
            if (ok) {
                const size_t row_bytes = static_cast<size_t>(tx_end - tx) * 4;
                for (uint32_t y = ty; y < ty_end; ++y) {
                    const uint8_t* tile_row = tile +
                            (static_cast<size_t>(y - ey0) * ew + (tx - ex0)) * 4;
                    uint8_t* out_row = output + static_cast<size_t>(y) * output_stride +
                            static_cast<size_t>(tx) * 4;
                    memcpy(out_row, tile_row, row_bytes);
                }
            }
            free(tile);
        }
    }
    prism::destroy_workspace(workspace);
    return ok;
}

void release_bitmaps(JNIEnv* env, jobject source, jobject output) {
    if (output != nullptr) AndroidBitmap_unlockPixels(env, output);
    if (source != nullptr) AndroidBitmap_unlockPixels(env, source);
}

}

namespace prism {

static bool grow_buffer(uint8_t*& buffer, size_t& capacity, size_t needed) {
    if (needed <= capacity) return true;
    auto* next = static_cast<uint8_t*>(malloc(needed));
    if (next == nullptr) return false;
    free(buffer);
    buffer = next;
    capacity = needed;
    return true;
}

void destroy_workspace(DecodeWorkspace& workspace) {
    free(workspace.hole_mask);
    free(workspace.next_mask);
    free(workspace.swap_frame);
    free(workspace.active_rows);
    free(workspace.next_active_rows);
    memset(&workspace, 0, sizeof(workspace));
}

bool decode_block_ws(DecodeWorkspace& workspace,
                     const uint8_t* source, size_t source_stride,
                     uint8_t* output, size_t output_stride,
                     uint32_t width, uint32_t height,
                     uint16_t lower_threshold, uint16_t upper_threshold,
                     const uint8_t fill[4], int iterations,
                     const uint8_t tables[3 * kTableSize]) {
    if (width == 0 || height == 0) return false;

    const size_t pixel_count = static_cast<size_t>(width) * height;
    const size_t frame_bytes = output_stride * height;
    if (!grow_buffer(workspace.hole_mask, workspace.hole_capacity, pixel_count)) return false;
    if (!grow_buffer(workspace.active_rows, workspace.row_capacity, height)) return false;
    if (iterations > 0) {
        if (!grow_buffer(workspace.next_mask, workspace.next_capacity, pixel_count)) return false;
        if (!grow_buffer(workspace.swap_frame, workspace.frame_capacity, frame_bytes)) return false;
        if (!grow_buffer(workspace.next_active_rows, workspace.next_row_capacity, height)) return false;
    }

    const int thread_count = resolve_thread_count(height);

    ExpandTask expand{};
    expand.source = source;
    expand.source_stride = source_stride;
    expand.output = output;
    expand.output_stride = output_stride;
    expand.hole_mask = workspace.hole_mask;
    expand.active_rows = workspace.active_rows;
    expand.width = width;
    expand.lower_threshold = lower_threshold;
    expand.upper_threshold = upper_threshold;
    for (int c = 0; c < 4; ++c) expand.fill[c] = fill[c];
    for (int c = 0; c < 3; ++c) {
        expand.flat_tables[c] = tables + c * kTableSize;
        load_channel_table(tables + c * kTableSize, expand.tables[c]);
    }
    {
        ExpandTask tasks[kMaxThreads];
        for (int i = 0; i < thread_count; ++i) tasks[i] = expand;
        run_rows<ExpandTask, expand_worker>(tasks, height, thread_count);
    }

    if (iterations > 0) {
        FillTask fill_task{};
        fill_task.width = width;
        fill_task.height = height;
        fill_task.stride = output_stride;
        fill_task.hole_mask = workspace.hole_mask;
        fill_task.next_mask = workspace.next_mask;
        fill_task.active_rows = workspace.active_rows;
        fill_task.next_active_rows = workspace.next_active_rows;

        for (int i = 0; i < iterations; ++i) {
            if (!any_active(fill_task.active_rows, height)) break;
            fill_task.input = output;
            fill_task.output = workspace.swap_frame;

            FillTask tasks[kMaxThreads];
            for (int t = 0; t < thread_count; ++t) tasks[t] = fill_task;
            run_rows<FillTask, fill_worker>(tasks, height, thread_count);

            const size_t row_bytes = static_cast<size_t>(width) * 4;
            for (uint32_t y = 0; y < height; ++y) {
                if (fill_task.active_rows[y] == 0) continue;
                const size_t row = static_cast<size_t>(y) * output_stride;
                memcpy(output + row, workspace.swap_frame + row, row_bytes);
            }
            const uint8_t* previous_mask = fill_task.hole_mask;
            fill_task.hole_mask = fill_task.next_mask;
            fill_task.next_mask = const_cast<uint8_t*>(previous_mask);
            const uint8_t* previous_rows = fill_task.active_rows;
            fill_task.active_rows = fill_task.next_active_rows;
            fill_task.next_active_rows = const_cast<uint8_t*>(previous_rows);
        }
    }
    return true;
}

}

extern "C" JNIEXPORT jboolean JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_decodeNative(
        JNIEnv* env, jobject,
        jobject source_bitmap, jobject output_bitmap,
        jint lower_threshold, jint upper_threshold,
        jint fill_r, jint fill_g, jint fill_b, jint fill_a,
        jint iterations,
        jbyteArray channel_tables) {

    if (env->GetArrayLength(channel_tables) < 3 * kTableSize) return JNI_FALSE;

    AndroidBitmapInfo src_info, out_info;
    if (AndroidBitmap_getInfo(env, source_bitmap, &src_info) < 0) return JNI_FALSE;
    if (AndroidBitmap_getInfo(env, output_bitmap, &out_info) < 0) return JNI_FALSE;
    if (src_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        out_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return JNI_FALSE;
    if (src_info.width != out_info.width || src_info.height != out_info.height) return JNI_FALSE;

    const uint32_t width = out_info.width;
    const uint32_t height = out_info.height;
    if (width == 0 || height == 0) return JNI_FALSE;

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
    const uint8_t fill[4] = {
            static_cast<uint8_t>(fill_r), static_cast<uint8_t>(fill_g),
            static_cast<uint8_t>(fill_b), static_cast<uint8_t>(fill_a)};

    const bool ok = decode_bitmap_tiled(
            static_cast<const uint8_t*>(src_pixels), src_info.stride,
            static_cast<uint8_t*>(out_pixels), out_info.stride,
            width, height,
            static_cast<uint16_t>(lower_threshold), static_cast<uint16_t>(upper_threshold),
            fill, iterations, tables);

    release_bitmaps(env, source_bitmap, output_bitmap);
    return ok ? JNI_TRUE : JNI_FALSE;
}
