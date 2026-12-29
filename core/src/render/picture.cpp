#include "render/picture.h"

#include <algorithm>
#include <zlib.h>

#define STB_IMAGE_IMPLEMENTATION
#define STBI_ONLY_PNG
#define STBI_ONLY_JPEG
#define STB_IMAGE_STATIC
#include "stb_image.h"

namespace pm {

std::vector<uint8_t> encodePicture(int width, int height, const std::vector<uint8_t>& pixels,
                                   const std::vector<uint8_t>& white) {
    if (width <= 0 || height <= 0 || width > 16384 || height > 16384 ||
        pixels.size() != size_t(width) * height * 4 || (!white.empty() && white.size() != pixels.size())) return {};
    std::vector<uint8_t> raw(pixels.size() + height);
    size_t out = 0;
    for (int y = height - 1; y >= 0; --y) {
        raw[out++] = 0;
        for (int x = 0; x < width; ++x) {
            size_t i = (size_t(y) * width + x) * 4;
            // White adds the fraction of background visible through all the layers.
            int alpha = white.empty() ? 255 : std::min(255, 255 + pixels[i] - white[i]);
            for (int c = 0; c < 3; ++c)
                raw[out++] = alpha ? uint8_t(std::min(255, (pixels[i + c] * 255 + alpha / 2) / alpha)) : 0;
            raw[out++] = uint8_t(alpha);
        }
    }
    uLongf size = compressBound(raw.size());
    std::vector<uint8_t> packed(size);
    if (compress2(packed.data(), &size, raw.data(), raw.size(), Z_BEST_SPEED) != Z_OK) return {};
    packed.resize(size);
    std::vector<uint8_t> png{137, 80, 78, 71, 13, 10, 26, 10};
    auto word = [&](uint32_t v) {
        for (int shift = 24; shift >= 0; shift -= 8) png.push_back(uint8_t(v >> shift));
    };
    auto chunk = [&](const char* name, const std::vector<uint8_t>& data) {
        word(uint32_t(data.size()));
        size_t start = png.size();
        png.insert(png.end(), name, name + 4);
        png.insert(png.end(), data.begin(), data.end());
        word(uint32_t(crc32(0, png.data() + start, uInt(data.size() + 4))));
    };
    chunk("IHDR", {0, 0, uint8_t(width >> 8), uint8_t(width), 0, 0, uint8_t(height >> 8), uint8_t(height), 8, 6, 0, 0, 0});
    chunk("IDAT", packed);
    chunk("IEND", {});
    return png;
}

Picture decodePicture(const std::vector<uint8_t>& file) {
    int w = 0, h = 0, channels = 0;
    unsigned char* data = stbi_load_from_memory(file.data(), int(file.size()), &w, &h, &channels, 4);
    if (!data) return {};
    std::vector<uint8_t> px(data, data + size_t(w) * size_t(h) * 4);
    stbi_image_free(data);
    // Halved, averaging each two by two, until it fits a texture every GPU takes.
    while (w > 2048 || h > 2048) {
        int nw = std::max(1, w / 2), nh = std::max(1, h / 2);
        std::vector<uint8_t> half(size_t(nw) * size_t(nh) * 4);
        for (int y = 0; y < nh; ++y)
            for (int x = 0; x < nw; ++x)
                for (int c = 0; c < 4; ++c) {
                    auto at = [&](int xx, int yy) { return px[(size_t(std::min(yy, h - 1)) * size_t(w) + size_t(std::min(xx, w - 1))) * 4 + size_t(c)]; };
                    half[(size_t(y) * size_t(nw) + size_t(x)) * 4 + size_t(c)] =
                        uint8_t((at(2 * x, 2 * y) + at(2 * x + 1, 2 * y) + at(2 * x, 2 * y + 1) + at(2 * x + 1, 2 * y + 1)) / 4);
                }
        px = std::move(half);
        w = nw;
        h = nh;
    }
    return {std::make_shared<const std::vector<uint8_t>>(std::move(px)), w, h};
}

}  // namespace pm
