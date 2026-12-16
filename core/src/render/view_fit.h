#pragma once

#include <algorithm>
#include <cmath>
#include <vector>

#include "display/display_mesh.h"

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

/**
 * How far back the camera sits so a sphere of [radius] round the model fits a view whose narrower
 * half-width is [tanHalf] (the tangent of its half angle), with room round it: the sphere takes
 * about three quarters of the narrower side, so a box's corners stay clear of the edges and the hint bar.
 */
inline float fitDistance(float radius, float tanHalf) {
    const float margin = 1.3f;
    return radius * margin / std::sin(std::atan(tanHalf));
}

/** True if the box lo..hi reaches past old_lo..old_hi by more than a hair. */
inline bool boxGrew(const float lo[3], const float hi[3], const float oldLo[3], const float oldHi[3]) {
    float eps = 1e-3f;
    for (int k = 0; k < 3; ++k)
        if (lo[k] < oldLo[k] - eps || hi[k] > oldHi[k] + eps) return true;
    return false;
}

/** Widens lo..hi to take in the x, y, z points in xyz. True if there were any. */
inline bool takePoints(const std::vector<float>& xyz, float lo[3], float hi[3]) {
    bool any = false;
    for (size_t i = 0; i + 2 < xyz.size(); i += 3) {
        any = true;
        for (int k = 0; k < 3; ++k) {
            lo[k] = std::min(lo[k], xyz[i + k]);
            hi[k] = std::max(hi[k], xyz[i + k]);
        }
    }
    return any;
}

/**
 * The box the view frames: round the bodies and sketches, leaving out construction planes, axes, points
 * and thread marks, which are sized to the model. With nothing but those it takes them in.
 * True if there's anything to frame.
 */
inline bool modelBox(const std::vector<DisplayMesh>& meshes, float lo[3], float hi[3]) {
    bool any = false;
    for (int pass = 0; pass < 2 && !any; ++pass)
        for (const auto& m : meshes) {
            if (pass == 0 && m.construction) continue;
            any = takePoints(m.positions, lo, hi) || any;
            for (const auto& e : m.edges) any = takePoints(e.points, lo, hi) || any;
        }
    return any;
}

/**
 * The zoom that keeps the camera where it is when what's framed changes size from oldRadius to newRadius,
 * as the camera's distance is the radius over the zoom.
 */
inline float steadyZoom(float zoom, float oldRadius, float newRadius) {
    if (!(oldRadius > 0) || !(newRadius > 0)) return zoom;
    return std::clamp(zoom * newRadius / oldRadius, 0.01f, 1000.0f);
}

/**
 * The largest zoom no more than [zoom] at which fits(zoom) holds, for moving the camera straight back until
 * something fits: halved until it fits, then narrowed down between the two. [zoom] if it already fits,
 * and [lowest] if nothing above it does.
 */
template <class Fits>
inline float backOffZoom(float zoom, Fits fits, float lowest = 0.01f) {
    if (fits(zoom)) return zoom;
    float out = zoom, in = zoom;
    do {
        out = in;
        in *= 0.5f;
        if (in <= lowest) return lowest;
    } while (!fits(in));
    // in fits and out doesn't.
    for (int i = 0; i < 16; ++i) {
        float mid = std::sqrt(in * out);
        if (fits(mid)) in = mid;
        else out = mid;
    }
    return in;
}

}  // namespace pm
