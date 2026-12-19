#ifndef TANKFACTORY_PRISM_TANK_COMMON_H
#define TANKFACTORY_PRISM_TANK_COMMON_H

#include <arm_neon.h>
#include <pthread.h>
#include <unistd.h>
#include <cstddef>
#include <cstdint>

namespace prism {

constexpr int kMaxThreads = 8;
constexpr int kTableSize = 256;

struct DecodeWorkspace {
    uint8_t* hole_mask;
    uint8_t* next_mask;
    uint8_t* swap_frame;
    uint8_t* active_rows;
    uint8_t* next_active_rows;
    size_t hole_capacity;
    size_t next_capacity;
    size_t frame_capacity;
    size_t row_capacity;
    size_t next_row_capacity;
};

void destroy_workspace(DecodeWorkspace& workspace);

bool decode_block_ws(DecodeWorkspace& workspace,
                     const uint8_t* source, size_t source_stride,
                     uint8_t* output, size_t output_stride,
                     uint32_t width, uint32_t height,
                     uint16_t lower_threshold, uint16_t upper_threshold,
                     const uint8_t fill[4], int iterations,
                     const uint8_t tables[3 * kTableSize]);

inline uint32_t diffusion_halo(int iterations) {
    return iterations > 0 ? static_cast<uint32_t>(iterations) * 2u + 2u : 0u;
}

struct ChannelTable {
    uint8x16x4_t quarters[4];
};

inline void load_channel_table(const uint8_t* src, ChannelTable& table) {
    for (int q = 0; q < 4; ++q) {
        const uint8_t* base = src + q * 64;
        table.quarters[q].val[0] = vld1q_u8(base);
        table.quarters[q].val[1] = vld1q_u8(base + 16);
        table.quarters[q].val[2] = vld1q_u8(base + 32);
        table.quarters[q].val[3] = vld1q_u8(base + 48);
    }
}

__attribute__((always_inline))
inline uint8x16_t lookup(const ChannelTable& table, uint8x16_t index) {
    uint8x16_t result = vqtbl4q_u8(table.quarters[0], index);
    result = vorrq_u8(result, vqtbl4q_u8(table.quarters[1], vsubq_u8(index, vdupq_n_u8(64))));
    result = vorrq_u8(result, vqtbl4q_u8(table.quarters[2], vsubq_u8(index, vdupq_n_u8(128))));
    result = vorrq_u8(result, vqtbl4q_u8(table.quarters[3], vsubq_u8(index, vdupq_n_u8(192))));
    return result;
}

inline int resolve_thread_count(uint32_t rows) {
    int count = static_cast<int>(sysconf(_SC_NPROCESSORS_ONLN));
    if (count <= 0) count = 4;
    if (count > kMaxThreads) count = kMaxThreads;
    if (static_cast<uint32_t>(count) > rows) count = static_cast<int>(rows);
    return count;
}

template <typename Task, void* (*Worker)(void*)>
void run_rows(Task* tasks, uint32_t height, int thread_count) {
    pthread_t threads[kMaxThreads];
    bool spawned[kMaxThreads]{};
    const uint32_t rows_per_thread = height / static_cast<uint32_t>(thread_count);
    const uint32_t remainder = height % static_cast<uint32_t>(thread_count);
    uint32_t cursor = 0;

    for (int i = 0; i < thread_count; ++i) {
        tasks[i].start_row = cursor;
        cursor += rows_per_thread + (static_cast<uint32_t>(i) < remainder ? 1u : 0u);
        tasks[i].end_row = cursor;
        spawned[i] = pthread_create(&threads[i], nullptr, Worker, &tasks[i]) == 0;
        if (!spawned[i]) Worker(&tasks[i]);
    }
    for (int i = 0; i < thread_count; ++i) {
        if (spawned[i]) pthread_join(threads[i], nullptr);
    }
}

}

#endif
