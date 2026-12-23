#include "prism_tank_common.h"

using prism::kTableSize;
using prism::Lut;

extern "C" JNIEXPORT void JNICALL
Java_io_github_domity_tankfactory_prismtank_PrismTankCoder_encode(
        JNIEnv* env, jobject, jobject cover_bitmap, jobject secret_bitmap, jobject output_bitmap,
        jbyteArray tables_array) {
    static constexpr uint8_t kCoverMask[17] = {
            0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF,
            0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF};
    uint8_t tables[2 * kTableSize];
    env->GetByteArrayRegion(tables_array, 0, 2 * kTableSize, reinterpret_cast<jbyte*>(tables));
    const Lut cover_lut(tables);
    const Lut secret_lut(tables + kTableSize);
    const Pixels cover = lock_pixels(env, cover_bitmap);
    const Pixels secret = lock_pixels(env, secret_bitmap);
    const Pixels output = lock_pixels(env, output_bitmap);

    parallel_rows(output.height, [=](uint32_t begin, uint32_t end) {
        for (uint32_t y = begin; y < end; ++y) {
            const uint8_t* cover_row = cover.data + static_cast<size_t>(y) * cover.stride;
            const uint8_t* secret_row = secret.data + static_cast<size_t>(y) * secret.stride;
            uint8_t* out_row = output.data + static_cast<size_t>(y) * output.stride;
            const uint8x16_t mask = vld1q_u8(kCoverMask + (y & 1));

            uint32_t x = 0;
            for (; x + 16 <= output.width; x += 16) {
                const uint8x16x4_t c = vld4q_u8(cover_row + x * 4);
                const uint8x16x4_t s = vld4q_u8(secret_row + x * 4);
                const uint8x16x4_t result{
                        vbslq_u8(mask, cover_lut(c.val[0]), secret_lut(s.val[0])),
                        vbslq_u8(mask, cover_lut(c.val[1]), secret_lut(s.val[1])),
                        vbslq_u8(mask, cover_lut(c.val[2]), secret_lut(s.val[2])),
                        vbslq_u8(mask, c.val[3], s.val[3])};
                vst4q_u8(out_row + x * 4, result);
            }
            for (; x < output.width; ++x) {
                const bool take_cover = ((x + y) & 1) == 0;
                const uint8_t* in = (take_cover ? cover_row : secret_row) + x * 4;
                const uint8_t* table = take_cover ? tables : tables + kTableSize;
                uint8_t* out = out_row + x * 4;
                out[0] = table[in[0]];
                out[1] = table[in[1]];
                out[2] = table[in[2]];
                out[3] = in[3];
            }
        }
    });

    AndroidBitmap_unlockPixels(env, output_bitmap);
    AndroidBitmap_unlockPixels(env, secret_bitmap);
    AndroidBitmap_unlockPixels(env, cover_bitmap);
}
