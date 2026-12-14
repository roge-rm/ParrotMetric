#include <catch2/catch_test_macros.hpp>

#include "render/view_fit.h"

using namespace pm;

namespace {
// Looks down -Z with no perspective: x and y map to clip space as they are, scaled by 0.1.
const float flat[16] = {0.1f, 0, 0, 0, 0, 0.1f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1};
}  // namespace

TEST_CASE("a box inside the view is in view") {
    float lo[3] = {-5, -5, 0}, hi[3] = {5, 5, 3};
    CHECK(boxInView(flat, lo, hi, -1, -1, 1, 1));
}

TEST_CASE("a box past an edge, or under a panel, is not in view") {
    float lo[3] = {-5, -5, 0}, hi[3] = {12, 5, 3};
    CHECK_FALSE(boxInView(flat, lo, hi, -1, -1, 1, 1));
    float lo2[3] = {-5, -5, 0}, hi2[3] = {5, 5, 3};
    CHECK_FALSE(boxInView(flat, lo2, hi2, -0.2f, -1, 1, 1));
}

TEST_CASE("a box behind the camera is not in view") {
    const float behind[16] = {0.1f, 0, 0, 0, 0, 0.1f, 0, 0, 0, 0, 0, -1, 0, 0, 0, 0};
    float lo[3] = {-1, -1, 1}, hi[3] = {1, 1, 2};
    CHECK_FALSE(boxInView(behind, lo, hi, -1, -1, 1, 1));
}

TEST_CASE("a box grew only when it reaches past the old one") {
    float oldLo[3] = {0, 0, 0}, oldHi[3] = {10, 10, 10};
    float inLo[3] = {1, 1, 1}, inHi[3] = {9, 9, 10};
    CHECK_FALSE(boxGrew(inLo, inHi, oldLo, oldHi));
    float outLo[3] = {0, 0, 0}, outHi[3] = {10, 10, 25};
    CHECK(boxGrew(outLo, outHi, oldLo, oldHi));
}
