#pragma once

#include <algorithm>
#include <cmath>

namespace pm {

/**
 * True if all eight corners of the box lo..hi are inside the rectangle
 * [x0, x1] x [y0, y1] (clip space, -1 to 1) when seen through the
 * column-major view-projection matrix vp, and in front of the camera.
 */
inline bool boxInView(const float* vp, const float lo[3], const float hi[3], float x0, float y0, float x1, float y1) {
    for (int i = 0; i < 8; ++i) {
        float p[4] = {(i & 1) ? hi[0] : lo[0], (i & 2) ? hi[1] : lo[1], (i & 4) ? hi[2] : lo[2], 1};
        float c[4];
        for (int r = 0; r < 4; ++r) c[r] = vp[r] * p[0] + vp[4 + r] * p[1] + vp[8 + r] * p[2] + vp[12 + r] * p[3];
        if (!(c[3] > 1e-6f)) return false;
        float x = c[0] / c[3], y = c[1] / c[3];
        if (x < x0 || x > x1 || y < y0 || y > y1) return false;
    }
    return true;
}

/** True if the box lo..hi reaches past old_lo..old_hi by more than a hair. */
inline bool boxGrew(const float lo[3], const float hi[3], const float oldLo[3], const float oldHi[3]) {
    float eps = 1e-3f;
    for (int k = 0; k < 3; ++k)
        if (lo[k] < oldLo[k] - eps || hi[k] > oldHi[k] + eps) return true;
    return false;
}

}  // namespace pm
