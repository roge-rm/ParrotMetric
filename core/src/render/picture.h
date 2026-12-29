#pragma once

#include <cstdint>
#include <memory>
#include <vector>

namespace pm {

/** A picture's pixels, RGBA from the top row down. */
struct Picture {
    std::shared_ptr<const std::vector<uint8_t>> rgba;
    int width = 0, height = 0;
};

/** Encode a bottom-up RGBA framebuffer. For transparency give the same view over black and white. */
std::vector<uint8_t> encodePicture(int width, int height, const std::vector<uint8_t>& pixels,
                                   const std::vector<uint8_t>& white = {});

/** A PNG or JPEG file's pixels, halved until neither side is over 2048. Empty if it can't be read. */
Picture decodePicture(const std::vector<uint8_t>& file);

}  // namespace pm
