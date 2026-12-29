#include <catch2/catch_approx.hpp>
#include <catch2/catch_test_macros.hpp>

#include <cmath>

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

TEST_CASE("the framed box goes round the bodies, not the planes and axes") {
    DisplayMesh body;
    body.body = true;
    body.positions = {0, 0, 0, 10, 10, 10};
    DisplayMesh axis;
    axis.construction = true;
    axis.edges.push_back({{5, 5, -40, 5, 5, 60}});
    float lo[3] = {1e30f, 1e30f, 1e30f}, hi[3] = {-1e30f, -1e30f, -1e30f};
    REQUIRE(modelBox({body, axis}, lo, hi));
    CHECK(lo[2] == 0);
    CHECK(hi[2] == 10);
}

TEST_CASE("a sketch far from the body is framed with it") {
    DisplayMesh body;
    body.body = true;
    body.positions = {0, 0, 0, 10, 10, 10};
    DisplayMesh sketch;
    sketch.edges.push_back({{0, 0, 300, 20, 0, 300}});
    DisplayMesh plane;
    plane.construction = true;
    plane.positions = {-500, -500, 0, 500, 500, 0};
    float lo[3] = {1e30f, 1e30f, 1e30f}, hi[3] = {-1e30f, -1e30f, -1e30f};
    REQUIRE(modelBox({body, sketch, plane}, lo, hi));
    CHECK(hi[2] == 300);
    CHECK(hi[0] == 20);
    CHECK(lo[0] == 0);
}

TEST_CASE("with only construction geometry the framed box takes it in") {
    DisplayMesh plane;
    plane.construction = true;
    plane.positions = {-25, -25, 0, 25, 25, 0};
    float lo[3] = {1e30f, 1e30f, 1e30f}, hi[3] = {-1e30f, -1e30f, -1e30f};
    REQUIRE(modelBox({plane}, lo, hi));
    CHECK(hi[0] == 25);
}

TEST_CASE("with no bodies the framed box takes in everything") {
    DisplayMesh sketch;
    sketch.edges.push_back({{0, 0, 0, 20, 0, 0}});
    float lo[3] = {1e30f, 1e30f, 1e30f}, hi[3] = {-1e30f, -1e30f, -1e30f};
    REQUIRE(modelBox({sketch}, lo, hi));
    CHECK(hi[0] == 20);
    float lo2[3] = {1e30f, 1e30f, 1e30f}, hi2[3] = {-1e30f, -1e30f, -1e30f};
    CHECK_FALSE(modelBox({}, lo2, hi2));
}

TEST_CASE("the camera stays put when what's framed changes size") {
    // The distance is the radius over the zoom.
    float zoom = 1.5f;
    float z = steadyZoom(zoom, 20, 50);
    CHECK(50 / z == Catch::Approx(20 / zoom));
    float back = steadyZoom(z, 50, 20);
    CHECK(back == Catch::Approx(zoom));
    CHECK(steadyZoom(2, 0, 10) == 2);
}

TEST_CASE("a fitted box leaves room round it") {
    // A 20 mm cube seen from the corner direction, in a view 0.4 radians either side of the middle.
    float t = std::tan(0.4f);
    float radius = std::sqrt(3.0f) * 10;
    float d = fitDistance(radius, t);
    // The sphere round the cube spans under 80% of the view's height, so no corner reaches the edge.
    float spans = std::asin(radius / d) / 0.4f;
    CHECK(spans < 0.8f);
    CHECK(spans > 0.6f);
}

namespace {
// Looks down -Z at the origin from distance d, in a view whose half-height is tan t either way.
void lookDown(float d, float t, float vp[16]) {
    const float m[16] = {1 / t, 0, 0, 0, 0, 1 / t, 0, 0, 0, 0, 0, -1, 0, 0, 0, d};
    std::copy(m, m + 16, vp);
}
float radiusOf(const float lo[3], const float hi[3]) {
    float d2 = 0;
    for (int k = 0; k < 3; ++k) d2 += (hi[k] - lo[k]) * (hi[k] - lo[k]);
    return std::sqrt(d2) * 0.5f;
}
}  // namespace

TEST_CASE("when the sketch changes the camera stays") {
    const float t = std::tan(0.4f);
    float lo[3] = {-10, -10, 0}, hi[3] = {10, 10, 0};
    float radius = radiusOf(lo, hi);
    float zoom = 1;
    const float distance = fitDistance(radius, t) / zoom;
    // Moving the camera back only when the box doesn't fit, as the renderer does.
    auto after = [&](const float newLo[3], const float newHi[3]) {
        float r = radiusOf(newLo, newHi);
        float z = steadyZoom(zoom, radius, r);
        if (boxGrew(newLo, newHi, lo, hi)) {
            auto fits = [&](float zz) {
                float vp[16];
                lookDown(fitDistance(r, t) / zz, t, vp);
                return boxInView(vp, newLo, newHi, -0.97f, -0.97f, 0.97f, 0.97f);
            };
            z = backOffZoom(z, fits);
        }
        return fitDistance(r, t) / z;
    };
    // Smaller, or bigger but still in view: the camera doesn't move.
    float smallLo[3] = {-1, -1, 0}, smallHi[3] = {1, 1, 0};
    CHECK(after(smallLo, smallHi) == Catch::Approx(distance));
    float midLo[3] = {-14, -14, 0}, midHi[3] = {14, 14, 0};
    CHECK(after(midLo, midHi) == Catch::Approx(distance));
    // Grown past the edges: it only moves back, far enough to take it in and not much further.
    float bigLo[3] = {-100, -100, 0}, bigHi[3] = {100, 100, 0};
    float d = after(bigLo, bigHi);
    CHECK(d > distance);
    CHECK(100 / (d * t) < 0.97f);
    CHECK(100 / (d * t) > 0.9f);
}

TEST_CASE("backing off finds the closest zoom that fits") {
    CHECK(backOffZoom(1.0f, [](float z) { return z <= 0.37f; }) == Catch::Approx(0.37f).epsilon(1e-3));
    CHECK(backOffZoom(0.5f, [](float) { return true; }) == 0.5f);
    CHECK(backOffZoom(1.0f, [](float) { return false; }, 0.01f) == 0.01f);
}

#include "render/picture.h"

TEST_CASE("presentation PNG keeps the top row and removes the background") {
    const std::vector<uint8_t> black = {0, 0, 0, 255, 100, 50, 0, 64};
    const std::vector<uint8_t> white = {255, 255, 255, 255, 227, 177, 127, 64};
    auto p = decodePicture(encodePicture(1, 2, black, white));
    REQUIRE(p.rgba);
    CHECK(*p.rgba == std::vector<uint8_t>{199, 100, 0, 128, 0, 0, 0, 0});
    auto solid = decodePicture(encodePicture(1, 2, black));
    REQUIRE(solid.rgba);
    CHECK(*solid.rgba == std::vector<uint8_t>{100, 50, 0, 255, 0, 0, 0, 255});
    CHECK(encodePicture(2, 2, black).empty());
}
