#include <jni.h>
#include <cstdint>
#include <cstring>

namespace {

constexpr size_t kNonceOffset = 16;
constexpr size_t kTagOffset = 28;

inline uint32_t load32(const uint8_t* bytes) {
    uint32_t value;
    memcpy(&value, bytes, 4);
    return value;
}

inline uint32_t rotl(uint32_t value, int count) {
    return (value << count) | (value >> (32 - count));
}

inline void quarter_round(uint32_t& a, uint32_t& b, uint32_t& c, uint32_t& d) {
    a += b; d = rotl(d ^ a, 16);
    c += d; b = rotl(b ^ c, 12);
    a += b; d = rotl(d ^ a, 8);
    c += d; b = rotl(b ^ c, 7);
}

void chacha20_block(uint32_t out[16], const uint32_t in[16]) {
    memcpy(out, in, 64);
    for (int i = 0; i < 10; ++i) {
        quarter_round(out[0], out[4], out[8], out[12]);
        quarter_round(out[1], out[5], out[9], out[13]);
        quarter_round(out[2], out[6], out[10], out[14]);
        quarter_round(out[3], out[7], out[11], out[15]);
        quarter_round(out[0], out[5], out[10], out[15]);
        quarter_round(out[1], out[6], out[11], out[12]);
        quarter_round(out[2], out[7], out[8], out[13]);
        quarter_round(out[3], out[4], out[9], out[14]);
    }
    for (int i = 0; i < 16; ++i) out[i] += in[i];
}

struct Poly1305 {
    uint32_t r[5];
    uint32_t h[5];
    uint32_t pad[4];

    explicit Poly1305(const uint8_t key[32]) : h{} {
        const uint32_t r0 = load32(key);
        const uint32_t r1 = load32(key + 4);
        const uint32_t r2 = load32(key + 8);
        const uint32_t r3 = load32(key + 12);
        r[0] = r0 & 0x03ffffff;
        r[1] = ((r0 >> 26) | (r1 << 6)) & 0x03ffff03;
        r[2] = ((r1 >> 20) | (r2 << 12)) & 0x03e03fff;
        r[3] = ((r2 >> 14) | (r3 << 18)) & 0x001fff03;
        r[4] = (r3 >> 8) & 0x000fe003;
        memcpy(pad, key + 16, 16);
    }

    void blocks(const uint8_t* m, size_t bytes, uint32_t hibit) {
        const uint64_t r0 = r[0], r1 = r[1], r2 = r[2], r3 = r[3], r4 = r[4];
        const uint64_t s1 = r1 * 5, s2 = r2 * 5, s3 = r3 * 5, s4 = r4 * 5;
        uint32_t h0 = h[0], h1 = h[1], h2 = h[2], h3 = h[3], h4 = h[4];
        for (; bytes >= 16; m += 16, bytes -= 16) {
            const uint32_t m0 = load32(m);
            const uint32_t m1 = load32(m + 4);
            const uint32_t m2 = load32(m + 8);
            const uint32_t m3 = load32(m + 12);
            h0 += m0 & 0x03ffffff;
            h1 += ((m0 >> 26) | (m1 << 6)) & 0x03ffffff;
            h2 += ((m1 >> 20) | (m2 << 12)) & 0x03ffffff;
            h3 += ((m2 >> 14) | (m3 << 18)) & 0x03ffffff;
            h4 += (m3 >> 8) | hibit;
            const uint64_t d0 = h0 * r0 + h1 * s4 + h2 * s3 + h3 * s2 + h4 * s1;
            uint64_t d1 = h0 * r1 + h1 * r0 + h2 * s4 + h3 * s3 + h4 * s2;
            uint64_t d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s4 + h4 * s3;
            uint64_t d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s4;
            uint64_t d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0;
            d1 += static_cast<uint32_t>(d0 >> 26);
            d2 += static_cast<uint32_t>(d1 >> 26);
            d3 += static_cast<uint32_t>(d2 >> 26);
            d4 += static_cast<uint32_t>(d3 >> 26);
            h0 = (static_cast<uint32_t>(d0) & 0x03ffffff) + static_cast<uint32_t>(d4 >> 26) * 5;
            h1 = (static_cast<uint32_t>(d1) & 0x03ffffff) + (h0 >> 26);
            h0 &= 0x03ffffff;
            h2 = static_cast<uint32_t>(d2) & 0x03ffffff;
            h3 = static_cast<uint32_t>(d3) & 0x03ffffff;
            h4 = static_cast<uint32_t>(d4) & 0x03ffffff;
        }
        h[0] = h0; h[1] = h1; h[2] = h2; h[3] = h3; h[4] = h4;
    }

    void authenticate(const uint8_t* data, size_t size, uint8_t mac[16]) {
        const size_t tail = size & 15;
        blocks(data, size - tail, 1 << 24);
        if (tail != 0) {
            uint8_t last[16] = {};
            memcpy(last, data + size - tail, tail);
            last[tail] = 1;
            blocks(last, 16, 0);
        }
        uint32_t c = h[1] >> 26; h[1] &= 0x03ffffff; h[2] += c;
        c = h[2] >> 26; h[2] &= 0x03ffffff; h[3] += c;
        c = h[3] >> 26; h[3] &= 0x03ffffff; h[4] += c;
        c = h[4] >> 26; h[4] &= 0x03ffffff; h[0] += c * 5;
        c = h[0] >> 26; h[0] &= 0x03ffffff; h[1] += c;
        uint32_t g0 = h[0] + 5; c = g0 >> 26; g0 &= 0x03ffffff;
        uint32_t g1 = h[1] + c; c = g1 >> 26; g1 &= 0x03ffffff;
        uint32_t g2 = h[2] + c; c = g2 >> 26; g2 &= 0x03ffffff;
        uint32_t g3 = h[3] + c; c = g3 >> 26; g3 &= 0x03ffffff;
        const uint32_t g4 = h[4] + c - (1 << 26);
        const uint32_t mask = (g4 >> 31) - 1;
        h[0] = (h[0] & ~mask) | (g0 & mask);
        h[1] = (h[1] & ~mask) | (g1 & mask);
        h[2] = (h[2] & ~mask) | (g2 & mask);
        h[3] = (h[3] & ~mask) | (g3 & mask);
        h[4] = (h[4] & ~mask) | (g4 & mask);
        const uint64_t f[2] = {
                (static_cast<uint64_t>(h[0]) | (static_cast<uint64_t>(h[1]) << 26)) +
                        pad[0] + (static_cast<uint64_t>(pad[1]) << 32),
                ((static_cast<uint64_t>(h[1]) >> 6) | (static_cast<uint64_t>(h[2]) << 20) |
                        (static_cast<uint64_t>(h[3]) << 46)) +
                        pad[2] + (static_cast<uint64_t>(pad[3]) << 32)};
        memcpy(mac, f, 16);
    }
};

bool process(uint8_t* data, size_t size, const uint8_t key[32], const uint8_t nonce[12],
             bool encrypt, uint8_t tag[16]) {
    uint32_t state[16] = {0x61707865, 0x3320646e, 0x79622d32, 0x6b206574};
    memcpy(state + 4, key, 32);
    memcpy(state + 13, nonce, 12);
    uint32_t block[16];
    chacha20_block(block, state);
    Poly1305 poly(reinterpret_cast<const uint8_t*>(block));

    if (!encrypt) {
        uint8_t mac[16];
        poly.authenticate(data, size, mac);
        uint8_t diff = 0;
        for (int i = 0; i < 16; ++i) diff |= mac[i] ^ tag[i];
        if (diff != 0) return false;
    }
    for (size_t offset = 0; offset < size; offset += 64) {
        ++state[12];
        chacha20_block(block, state);
        uint8_t stream[64];
        memcpy(stream, block, 64);
        const size_t chunk = size - offset < 64 ? size - offset : 64;
        for (size_t i = 0; i < chunk; ++i) data[offset + i] ^= stream[i];
    }
    if (encrypt) poly.authenticate(data, size, tag);
    return true;
}

}

extern "C" JNIEXPORT jboolean JNICALL
Java_io_github_domity_tankfactory_encrypt_EncryptCoder_process(
        JNIEnv* env, jobject, jbyteArray data_array, jint offset, jbyteArray header_array,
        jbyteArray key_array, jboolean encrypt) {
    uint8_t key[32];
    uint8_t nonce[12];
    uint8_t tag[16];
    env->GetByteArrayRegion(key_array, 0, 32, reinterpret_cast<jbyte*>(key));
    env->GetByteArrayRegion(header_array, kNonceOffset, 12, reinterpret_cast<jbyte*>(nonce));
    env->GetByteArrayRegion(header_array, kTagOffset, 16, reinterpret_cast<jbyte*>(tag));
    const size_t size = static_cast<size_t>(env->GetArrayLength(data_array) - offset);
    auto* data = static_cast<uint8_t*>(env->GetPrimitiveArrayCritical(data_array, nullptr));
    const bool valid = process(data + offset, size, key, nonce, encrypt, tag);
    env->ReleasePrimitiveArrayCritical(data_array, data, 0);
    if (encrypt) env->SetByteArrayRegion(header_array, kTagOffset, 16, reinterpret_cast<jbyte*>(tag));
    return valid;
}
