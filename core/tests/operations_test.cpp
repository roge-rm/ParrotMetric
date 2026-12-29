#include <BRep_Tool.hxx>
#include <BRepMesh_IncrementalMesh.hxx>
#include <BRepBuilderAPI_MakeWire.hxx>
#include <TColgp_HArray1OfPnt.hxx>
#include <GeomAPI_Interpolate.hxx>
#include <catch2/catch_approx.hpp>
#include <catch2/catch_test_macros.hpp>
#include <catch2/matchers/catch_matchers_string.hpp>

#include <BRepAdaptor_Curve.hxx>
#include <BRepBuilderAPI_MakeEdge.hxx>
#include <BRepAdaptor_Surface.hxx>
#include <BRepGProp.hxx>
#include <TopExp_Explorer.hxx>
#include <TopoDS.hxx>
#include <GProp_GProps.hxx>
#include <BRepAlgoAPI_Common.hxx>

#include <algorithm>
#include <BRepBndLib.hxx>
#include <Bnd_Box.hxx>
#include <TopExp.hxx>
#include <TopTools_IndexedMapOfShape.hxx>
#include <cmath>

#include "model/operations.h"
#include "sketch/regions.h"

using namespace pm;

namespace {

SketchCurve line(int id, double x1, double y1, double x2, double y2) {
    SketchCurve c;
    c.kind = SketchCurve::Line; c.id = id; c.x1 = x1; c.y1 = y1; c.x2 = x2; c.y2 = y2;
    return c;
}

SketchCurve circle(int id, double x, double y, double r) {
    SketchCurve c;
    c.kind = SketchCurve::Circle; c.id = id; c.x1 = x; c.y1 = y; c.r = r;
    return c;
}

std::vector<SketchCurve> rectangle(double w, double h) {
    return {line(1, 0, 0, w, 0), line(2, w, 0, w, h), line(3, w, h, 0, h), line(4, 0, h, 0, 0)};
}

double volume(const NamedShape& s) {
    GProp_GProps props;
    BRepGProp::VolumeProperties(s.shape, props);
    return props.Mass();
}

bool has(const std::vector<std::string>& names, const std::string& n) {
    return std::find(names.begin(), names.end(), n) != names.end();
}

const gp_Ax3 top(gp::XOY());

}  // namespace

TEST_CASE("an extruded rectangle names its sides by the lines they came from") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    CHECK(volume(box) == Catch::Approx(8000));
    auto faces = box.faceNames();
    CHECK(faces.size() == 6);
    for (auto n : {"F1.s1", "F1.s2", "F1.s3", "F1.s4", "F1.start", "F1.end"}) CHECK(has(faces, n));
    CHECK(box.findEdges("F1.end|F1.s1").size() == 1);
}

TEST_CASE("a symmetric extrude goes both ways") {
    NamedShape box = extrude(1, top, rectangle(10, 10), {{{1, 2, 3, 4}, 5, 5}}, 5, 5);
    CHECK(volume(box) == Catch::Approx(1000));
}

TEST_CASE("a fillet finds its edge again after the sketch under it changes") {
    auto build = [](double width) {
        NamedShape box = extrude(1, top, rectangle(width, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
        return fillet(2, box, {"F1.end|F1.s1"}, 2);
    };
    NamedShape a = build(40);
    NamedShape b = build(60);
    // The same edge, rounded, in both: the box less a quarter of a 2 mm square, plus a quarter circle.
    const double lost = (4 - M_PI) * 1.0;
    CHECK(volume(a) == Catch::Approx(8000 - lost * 40).epsilon(1e-6));
    CHECK(volume(b) == Catch::Approx(12000 - lost * 60).epsilon(1e-6));
    CHECK(has(b.faceNames(), "F2.r(F1.end|F1.s1)"));
}

TEST_CASE("a cut keeps the names of what it cuts and names the hole by its circle") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    NamedShape tool = extrude(2, top, {circle(5, 20, 10, 4)}, {{{5}, 20, 10}}, 20, 5);
    NamedShape cut = combine(2, box, tool, Combine::Cut);
    CHECK(volume(cut) == Catch::Approx(8000 - M_PI * 16 * 10).epsilon(1e-6));
    auto faces = cut.faceNames();
    CHECK(has(faces, "F1.s1"));
    CHECK(has(faces, "F1.end"));
    CHECK(has(faces, "F2.s5"));
    // The rim of the hole on top can be rounded.
    NamedShape rounded = fillet(3, cut, {"F1.end|F2.s5"}, 1);
    CHECK(volume(rounded) < volume(cut));
}

TEST_CASE("a revolved rectangle makes a ring") {
    // A 2 x 10 rectangle, 8 to 10 mm from the y axis, turned all the way round it.
    std::vector<SketchCurve> r = {line(1, 8, 0, 10, 0), line(2, 10, 0, 10, 10), line(3, 10, 10, 8, 10), line(4, 8, 10, 8, 0)};
    NamedShape ring = revolve(1, top, r, {{{1, 2, 3, 4}, 9, 5}}, 0, 0, 0, 1, 2 * M_PI);
    CHECK(volume(ring) == Catch::Approx(M_PI * (100 - 64) * 10).epsilon(1e-6));
}

TEST_CASE("regions with the same curves round them are told apart by where they were picked") {
    std::vector<SketchCurve> c = {circle(1, 0, 0, 10), circle(2, 12, 0, 10)};
    NamedShape left = extrude(1, top, c, {{{1, 2}, -5, 0}}, 1, 0);
    NamedShape right = extrude(1, top, c, {{{1, 2}, 17, 0}}, 1, 0);
    GProp_GProps pl, pr;
    BRepGProp::VolumeProperties(left.shape, pl);
    BRepGProp::VolumeProperties(right.shape, pr);
    CHECK(pl.CentreOfMass().X() < 0);
    CHECK(pr.CentreOfMass().X() > 12);
}

TEST_CASE("a fillet too big fails with a reason") {
    NamedShape box = extrude(1, top, rectangle(10, 10), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    CHECK_THROWS_WITH(fillet(2, box, {"F1.end|F1.s1"}, 20), Catch::Matchers::Equals("The fillet doesn't fit"));
    CHECK_THROWS_WITH(fillet(2, box, {"F9.end|F9.s1"}, 1), Catch::Matchers::Equals("The edges to round aren't there any more"));
}

TEST_CASE("a shell leaves walls round an open top") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    NamedShape cup = shell(2, box, {"F1.end"}, 2);
    // The box less the hollow: 36 x 16 x 8 taken out.
    CHECK(volume(cup) == Catch::Approx(8000 - 36 * 16 * 8).epsilon(1e-4));
    CHECK(has(cup.faceNames(), "F1.s1"));
}

TEST_CASE("areas extruded side by side make one end face, not one per area") {
    // Two rectangles sharing a side, 20 x 10 each.
    std::vector<SketchCurve> c = {line(1, 0, 0, 20, 0), line(2, 20, 0, 20, 10), line(3, 20, 10, 0, 10), line(4, 0, 10, 0, 0),
                                  line(5, 20, 0, 40, 0), line(6, 40, 0, 40, 10), line(7, 40, 10, 20, 10)};
    NamedShape block = extrude(1, top, c, {{{1, 2, 3, 4}, 10, 5}, {{2, 5, 6, 7}, 30, 5}}, 5, 0);
    CHECK(volume(block) == Catch::Approx(40 * 10 * 5));
    auto names = block.faceNames();
    CHECK(std::count(names.begin(), names.end(), "F1.end") == 1);
    CHECK(std::count(names.begin(), names.end(), "F1.start") == 1);
    // The front and back are still a side for each line: nothing a later step names goes away.
    CHECK(names.size() == 8);
    CHECK(std::count(names.begin(), names.end(), "F1.s5") == 1);
}

TEST_CASE("a shell names each inside face after the face it lines") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    NamedShape cup = shell(2, box, {"F1.end"}, 2);
    auto names = cup.faceNames();
    std::string all;
    for (const auto& n : names) all += n + " ";
    INFO(all);
    CHECK(has(names, "F2.in(F1.start)"));
    CHECK(has(names, "F2.in(F1.s1)"));
    // The floor inside is flat and 2 up from the bottom.
    gp_Ax3 floor = facePlane(cup, "F2.in(F1.start)");
    CHECK(std::abs(floor.Location().Z()) == Catch::Approx(2));
}

TEST_CASE("a lip stands round the opening of a shell, and its groove is wider") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    NamedShape cup = shell(2, box, {"F1.end"}, 2);
    // The rim: the flat face at the top.
    std::string rim;
    for (const auto& n : cup.faceNames()) {
        try {
            if (std::abs(facePlane(cup, n).Location().Z() - 10) < 1e-6) rim = n;
        } catch (const std::exception&) {}
    }
    REQUIRE(!rim.empty());
    const double pi = 3.14159265358979;
    // Round the 36 x 16 opening, 1 wide with round outside corners, 2 tall.
    NamedShape lip = lipTool(3, cup, rim, 0, 1, 2, "l");
    CHECK(volume(lip) == Catch::Approx((104 + pi) * 2).epsilon(1e-3));
    CHECK(bounds(lip)[5] == Catch::Approx(12));
    CHECK(has(lip.faceNames(), "F3.l0"));
    // 0.2 bigger all round and 0.2 deeper.
    NamedShape groove = lipTool(3, cup, rim, -0.2, 1.2, 2.2, "g");
    CHECK(volume(groove) == Catch::Approx((36 * 16 + 104 * 1.2 + pi * 1.44 - 35.6 * 15.6) * 2.2).epsilon(1e-3));
    CHECK_THROWS_WITH(lipTool(3, box, "F1.start", 0, 1, 2, "l"), Catch::Matchers::Equals("Pick the top of a wall, round an opening"));
    // A floor with a post standing on it has no opening.
    NamedShape post = primitive(4, gp_Ax3(gp_Pnt(0, 0, 2), gp_Dir(0, 0, 1)), Primitive::Cylinder, 20, 10, 6, 5, 0);
    NamedShape withPost = combine(5, cup, post, Combine::Join);
    std::string floor;
    for (const auto& name : withPost.faceNames()) {
        try {
            if (std::abs(facePlane(withPost, name).Location().Z() - 2) < 1e-6) floor = name;
        } catch (const std::exception&) {}
    }
    REQUIRE(!floor.empty());
    CHECK_THROWS_WITH(lipTool(6, withPost, floor, 0, 1, 2, "l"), Catch::Matchers::Equals("Pick the top of a wall, round an opening"));
}

TEST_CASE("an edge's tangent chain goes round a rounded outline and no further") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    // Round the four upright edges.
    std::vector<std::string> upright;
    for (const auto& n : box.edgeNames()) {
        Bnd_Box b;
        for (const auto& e : box.findEdges(n)) BRepBndLib::Add(e, b);
        double x0, y0, z0, x1, y1, z1;
        b.Get(x0, y0, z0, x1, y1, z1);
        if (z1 - z0 > 9 && std::find(upright.begin(), upright.end(), n) == upright.end()) upright.push_back(n);
    }
    REQUIRE(upright.size() == 4);
    NamedShape rounded = fillet(2, box, upright, 3);
    TopTools_IndexedMapOfShape edges;
    TopExp::MapShapes(rounded.shape, TopAbs_EDGE, edges);
    // The top outline: four lines and four arcs at z = 10.
    std::vector<int> topEdges;
    for (int i = 1; i <= edges.Extent(); ++i) {
        Bnd_Box b;
        BRepBndLib::Add(edges(i), b);
        double x0, y0, z0, x1, y1, z1;
        b.Get(x0, y0, z0, x1, y1, z1);
        if (z0 > 10 - 1e-3) topEdges.push_back(i - 1);
    }
    REQUIRE(topEdges.size() == 8);
    auto chain = tangentChain(rounded.shape, topEdges[0]);
    std::sort(chain.begin(), chain.end());
    CHECK(chain == topEdges);
}

TEST_CASE("snap-fit clips hang from a face with hooks pointing out, and their catches are a gap bigger") {
    // A lid's underside at z = 0 facing down; clips at x = 18 and x = -18, the lid's middle at the origin.
    gp_Ax3 under(gp_Pnt(0, 0, 0), gp_Dir(0, 0, -1), gp_Dir(1, 0, 0));
    NamedShape clips = snapFitTool(1, under, {{18, 0}, {-18, 0}}, gp_Pnt(0, 0, 0), 8, 6, 1.5, 1, 1.5, 0.2, false, "c");
    // Each: beam 1.5 x 6 x 8, hook a triangle 1 by 1.5, 6 wide.
    CHECK(volume(clips) == Catch::Approx(2 * (1.5 * 6 * 8 + 0.5 * 1 * 1.5 * 6)).epsilon(1e-6));
    auto box = bounds(clips);
    CHECK(box[0] == Catch::Approx(-19).margin(1e-6));  // the left hook reaches out to -18 - 1
    CHECK(box[3] == Catch::Approx(19).margin(1e-6));
    CHECK(box[2] == Catch::Approx(-8).margin(1e-6));   // hanging down
    NamedShape catches = snapFitTool(1, under, {{18, 0}}, gp_Pnt(0, 0, 0), 8, 6, 1.5, 1, 1.5, 0.2, true, "k");
    CHECK(volume(catches) == Catch::Approx(1.4 * 6.4 * 1.9).epsilon(1e-6));
    CHECK_THROWS_WITH(snapFitTool(1, under, {}, gp_Pnt(0, 0, 0), 8, 6, 1.5, 1, 1.5, 0.2, false, "c"), Catch::Matchers::Equals("Put points in the sketch where the clips go"));
}

TEST_CASE("a shell keeps the inside corner of an L sharp") {
    // An L, 40 by 30 with arms 15 wide, 20 high and open at the top.
    std::vector<SketchCurve> l = {line(1, 0, 0, 40, 0), line(2, 40, 0, 40, 15), line(3, 40, 15, 15, 15),
                                  line(4, 15, 15, 15, 30), line(5, 15, 30, 0, 30), line(6, 0, 30, 0, 0)};
    NamedShape block = extrude(1, top, l, {{{1, 2, 3, 4, 5, 6}, 5, 5}}, 20, 0);
    NamedShape cup = shell(2, block, {"F1.end"}, 2);
    // The inside is the L 2 in from each side, 18 deep, with a square corner: 36 x 11 + 11 x 15 = 561 mm2.
    CHECK(volume(cup) == Catch::Approx(volume(block) - 561 * 18).epsilon(1e-4));
}

TEST_CASE("a draft tilts the sides") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    NamedShape tilted = draft(2, box, {"F1.s1", "F1.s2", "F1.s3", "F1.s4"}, "F1.start", 5 * M_PI / 180);
    CHECK(volume(tilted) < volume(box));
    CHECK(volume(tilted) > volume(box) * 0.8);
}

TEST_CASE("a mirrored copy keeps the old names inside its own") {
    NamedShape box = extrude(1, top, rectangle(10, 10), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    // Mirror across the YZ plane: x becomes -x.
    const double m[12] = {-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
    NamedShape copy = transformed(2, box, m, "m");
    CHECK(volume(copy) == Catch::Approx(1000));
    CHECK(has(copy.faceNames(), "F2.m(F1.end)"));
    GProp_GProps p;
    BRepGProp::VolumeProperties(copy.shape, p);
    CHECK(p.CentreOfMass().X() == Catch::Approx(-5));
}

TEST_CASE("a plane through a body splits it in two") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    auto pieces = split(2, box, gp_Pnt(10, 0, 0), gp_Dir(1, 0, 0));
    REQUIRE(pieces.size() == 2);
    double a = volume(pieces[0]), b = volume(pieces[1]);
    CHECK(std::min(a, b) == Catch::Approx(2000));
    CHECK(std::max(a, b) == Catch::Approx(6000));
    CHECK_THROWS(split(2, box, gp_Pnt(100, 0, 0), gp_Dir(1, 0, 0)));
}

TEST_CASE("holes go down from the top face") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    gp_Ax3 onTop(gp_Pnt(0, 0, 10), gp::DZ(), gp::DX());
    NamedShape through = holeTool(2, onTop, {{10, 10}, {30, 10}}, 4, 0, HoleKind::Simple, 0, 0);
    NamedShape drilled = combine(2, box, through, Combine::Cut);
    CHECK(volume(drilled) == Catch::Approx(8000 - 2 * M_PI * 4 * 10).epsilon(1e-4));
    NamedShape bored = holeTool(3, onTop, {{20, 10}}, 4, 6, HoleKind::Counterbore, 8, 2);
    NamedShape withBore = combine(3, box, bored, Combine::Cut);
    CHECK(volume(withBore) == Catch::Approx(8000 - M_PI * 16 * 2 - M_PI * 4 * 4).epsilon(1e-3));
}

TEST_CASE("an edge whose name went away is found again by its shape") {
    NamedShape before = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    auto edge = signatureOf(before, "F1.end|F1.s1", true);
    REQUIRE(edge.size() == 10);
    auto face = signatureOf(before, "F1.s2", false);
    REQUIRE(face.size() == 10);
    CHECK(signatureOf(before, "F1.s9", false).empty());

    // The same box, a little longer, with its first line redrawn as line 9.
    auto curves = rectangle(42, 20);
    curves[0].id = 9;
    NamedShape after = extrude(1, top, curves, {{{9, 2, 3, 4}, 5, 5}}, 10, 0);
    CHECK(after.findEdges("F1.end|F1.s1").empty());
    CHECK(relocate(after, edge) == "F1.end|F1.s9");
    CHECK(relocate(after, face) == "F1.s2");

    // Nothing near enough: a much smaller box far away.
    NamedShape other = extrude(1, top, rectangle(2, 2), {{{1, 2, 3, 4}, 1, 1}}, 1, 0);
    auto far = signatureOf(after, "F1.s3", false);
    for (auto& v : {2, 3, 4}) far[size_t(v)] += 500;
    CHECK(relocate(other, far).empty());
}

TEST_CASE("a tapered extrude narrows going forward") {
    NamedShape box = extrude(1, top, rectangle(20, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0, 10 * M_PI / 180);
    // Each side leans in by 10 tan 10° at the top: a frustum of a square pyramid.
    double t = 10 * std::tan(10 * M_PI / 180);
    double a = 20 * 20, b = (20 - 2 * t) * (20 - 2 * t);
    CHECK(volume(box) == Catch::Approx(10.0 / 3 * (a + b + std::sqrt(a * b))).epsilon(1e-3));
    CHECK(has(box.faceNames(), "F1.s1"));
}

TEST_CASE("a chamfer can take two distances, or a distance and an angle") {
    NamedShape box = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    NamedShape two = chamfer(2, box, {"F1.end|F1.s1"}, 1, ChamferKind::TwoDistances, 2);
    CHECK(volume(two) == Catch::Approx(8000 - 0.5 * 1 * 2 * 40));
    NamedShape angled = chamfer(2, box, {"F1.end|F1.s1"}, 2, ChamferKind::DistanceAngle, M_PI / 4);
    CHECK(volume(angled) == Catch::Approx(8000 - 0.5 * 2 * 2 * 40));
    CHECK_THROWS(chamfer(2, box, {"F1.end|F1.s1"}, 2, ChamferKind::DistanceAngle, M_PI / 2));
}

TEST_CASE("a move with no tag keeps each face's name") {
    NamedShape box = extrude(1, top, rectangle(10, 10), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    // Twice the size, turned so z goes to y, and moved.
    const double m[12] = {2, 0, 0, 5, 0, 0, -2, 0, 0, 2, 0, 1};
    NamedShape out = transformed(2, box, m, "");
    CHECK(volume(out) == Catch::Approx(8000));
    auto before = box.faceNames(), after = out.faceNames();
    std::sort(before.begin(), before.end());
    std::sort(after.begin(), after.end());
    CHECK(before == after);
    NamedShape rounded = fillet(3, out, {"F1.end|F1.s1"}, 1);
    CHECK(volume(rounded) < volume(out));
}

TEST_CASE("a solid can be scaled unevenly") {
    NamedShape box = extrude(1, top, rectangle(10, 10), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    const double m[12] = {2, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0.5, 0};
    NamedShape out = transformed(2, box, m, "s");
    CHECK(volume(out) == Catch::Approx(1000));
    CHECK(has(out.faceNames(), "F2.s(F1.end)"));
}

TEST_CASE("a solid scaled unevenly about its middle") {
    std::vector<SketchCurve> curves = {line(1, 14, -4.5, 26, -4.5), line(2, 26, -4.5, 26, 4.5), line(3, 26, 4.5, 14, 4.5), line(4, 14, 4.5, 14, -4.5)};
    NamedShape box = extrude(1, top, curves, {{{1, 2, 3, 4}, 20, 0}}, 10, 0);
    // Three times as tall about its middle, (20, 0, 5).
    const double m[12] = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 3, -10};
    NamedShape out = transformed(2, box, m, "t");
    CHECK(volume(out) == Catch::Approx(12 * 9 * 30));
}

TEST_CASE("uneven scaling works on rounded, bevelled, tapered and curved solids") {
    const double m[12] = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 3, -10};  // Three times as tall about z = 5.
    NamedShape box = extrude(1, top, rectangle(20, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    std::vector<std::pair<const char*, NamedShape>> shapes = {
        {"chamfered", chamfer(2, box, {"F1.end|F1.s1"}, 2)},
        {"two-distance chamfer", chamfer(2, box, {"F1.end|F1.s1", "F1.end|F1.s2"}, 1, ChamferKind::TwoDistances, 3)},
        {"filleted", fillet(2, box, {"F1.end|F1.s1", "F1.end|F1.s2"}, 3)},
        {"tapered", extrude(1, top, rectangle(20, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0, 0.1)},
        {"cylinder", extrude(1, top, {circle(1, 0, 0, 8)}, {{{1}, 0, 0}}, 10, 0)},
        {"with a hole", combine(3, box, extrude(2, top, {circle(1, 10, 10, 4)}, {{{1}, 10, 10}}, 10, 0), Combine::Cut)},
    };
    for (auto& [what, shape] : shapes) {
        INFO(what);
        NamedShape out = transformed(9, shape, m, "s");
        // Measured closely: the scaled shape's curved faces are splines.
        GProp_GProps props;
        BRepGProp::VolumeProperties(out.shape, props, 1e-7);
        CHECK(props.Mass() == Catch::Approx(3 * volume(shape)).epsilon(1e-3));
    }
}

TEST_CASE("scaling unevenly keeps flat faces flat") {
    NamedShape box = extrude(1, top, rectangle(20, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    const double m[12] = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 3, -10};
    NamedShape out = transformed(9, box, m, "s");
    int flat = 0, faces = 0;
    for (TopExp_Explorer f(out.shape, TopAbs_FACE); f.More(); f.Next()) {
        faces++;
        if (BRepAdaptor_Surface(TopoDS::Face(f.Current())).GetType() == GeomAbs_Plane) flat++;
    }
    CHECK(faces == 6);
    CHECK(flat == 6);
    int straight = 0;
    for (TopExp_Explorer e(out.shape, TopAbs_EDGE); e.More(); e.Next())
        if (BRepAdaptor_Curve(TopoDS::Edge(e.Current())).GetType() == GeomAbs_Line) straight++;
    CHECK(straight == 24);  // Each of the 12 edges, seen from both its faces.

    // What comes after still works: a fillet on it, and a sketch on its top.
    NamedShape rounded = fillet(10, out, {"F9.s(F1.end)|F9.s(F1.s1)"}, 2);
    CHECK(volume(rounded) < volume(out));
    gp_Ax3 onTop = facePlane(out, "F9.s(F1.end)");
    CHECK(onTop.Location().Z() == Catch::Approx(20));
}

TEST_CASE("a line poking into a rectangle doesn't stop it extruding") {
    auto curves = rectangle(40, 20);
    curves.push_back(line(5, 20, -10, 20, 10));
    auto regions = findRegions(curves);
    REQUIRE(regions.size() == 1);
    NamedShape body = extrude(1, top, curves, {{regions[0].curveIds, 30, 15}}, 10, 0);
    CHECK(volume(body) == Catch::Approx(8000));
}

TEST_CASE("primitives have the sizes asked for and stand on their plane") {
    const double pi = 3.14159265358979;
    CHECK(volume(primitive(1, top, Primitive::Box, 0, 0, 10, 20, 30)) == Catch::Approx(6000));
    CHECK(volume(primitive(1, top, Primitive::Cylinder, 0, 0, 10, 20, 0)) == Catch::Approx(pi * 25 * 20));
    CHECK(volume(primitive(1, top, Primitive::Sphere, 0, 0, 10, 0, 0)) == Catch::Approx(4.0 / 3 * pi * 125).epsilon(1e-4));
    CHECK(volume(primitive(1, top, Primitive::Torus, 0, 0, 40, 10, 0)) == Catch::Approx(2 * pi * pi * 20 * 25).epsilon(1e-4));
    CHECK(volume(primitive(1, top, Primitive::Cone, 0, 0, 10, 0, 12)) == Catch::Approx(pi * 25 * 12 / 3).epsilon(1e-4));

    NamedShape box = primitive(3, top, Primitive::Box, 5, 7, 10, 20, 30);
    auto b = bounds(box);
    CHECK(b[0] == Catch::Approx(0).margin(1e-6));
    CHECK(b[1] == Catch::Approx(-3).margin(1e-6));
    CHECK(b[2] == Catch::Approx(0).margin(1e-6));
    CHECK(b[5] == Catch::Approx(30).margin(1e-6));
    auto names = box.faceNames();
    std::sort(names.begin(), names.end());
    CHECK(names == std::vector<std::string>{"F3.end", "F3.start", "F3.x0", "F3.x1", "F3.y0", "F3.y1"});
    CHECK_THROWS(primitive(1, top, Primitive::Torus, 0, 0, 10, 10, 0));
}

TEST_CASE("a thin extrude keeps only a wall inside the sketch's edges") {
    NamedShape wall = extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0, 0, 2);
    CHECK(volume(wall) == Catch::Approx((800 - 36 * 16) * 10));
    // The outside keeps its names.
    auto names = wall.faceNames();
    CHECK(std::count(names.begin(), names.end(), "F1.s1") == 1);
    CHECK_THROWS(extrude(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0, 0, 15));
}

TEST_CASE("minimum clearance between cylinders") {
    NamedShape a = primitive(1, top, Primitive::Cylinder, 0, 0, 10, 30, 0);
    GapLocation out;
    REQUIRE(locateGap(a, primitive(2, top, Primitive::Cylinder, 10.2, 0, 10, 30, 0), out));
    CHECK(out.x == Catch::Approx(5.1));
    CHECK(out.faces.size() >= 2);
    CHECK(minimumGap(a, primitive(2, top, Primitive::Cylinder, 10.2, 0, 10, 30, 0)) == Catch::Approx(0.2));
    CHECK(minimumGap(a, primitive(3, top, Primitive::Cylinder, 9, 0, 10, 30, 0)) < 1e-6);
}

TEST_CASE("a body split by another comes apart where they cross") {
    NamedShape block = primitive(1, top, Primitive::Box, 0, 0, 20, 20, 10);
    NamedShape rod = primitive(2, top, Primitive::Cylinder, 0, 0, 10, 30, 0);
    auto pieces = splitBy(3, block, rod);
    REQUIRE(pieces.size() == 2);
    double total = volume(pieces[0]) + volume(pieces[1]);
    CHECK(total == Catch::Approx(4000));
    const double pi = 3.14159265358979;
    double inside = std::min(volume(pieces[0]), volume(pieces[1]));
    CHECK(inside == Catch::Approx(pi * 25 * 10).epsilon(1e-4));
    CHECK(overlapVolume(block, rod) == Catch::Approx(pi * 25 * 10).epsilon(1e-4));
    CHECK(overlapVolume(block, primitive(4, top, Primitive::Box, 100, 0, 5, 5, 5)) == 0);
}

TEST_CASE("solids overlap when they share volume or a face, not just an edge") {
    NamedShape block = primitive(1, top, Primitive::Box, 0, 0, 20, 20, 10);
    CHECK(overlaps(block, primitive(2, top, Primitive::Box, 10, 0, 20, 20, 10)));
    // Side by side, sharing a face: a join makes one solid.
    CHECK(overlaps(block, primitive(3, top, Primitive::Box, 20, 0, 20, 20, 10)));
    // Only an edge in common, or a gap.
    CHECK_FALSE(overlaps(block, primitive(4, top, Primitive::Box, 20, 20, 20, 20, 10)));
    CHECK_FALSE(overlaps(block, primitive(5, top, Primitive::Box, 21, 0, 20, 20, 10)));
}

TEST_CASE("each corner of a box has a name it can be found by") {
    NamedShape box = primitive(1, top, Primitive::Box, 0, 0, 10, 20, 30);
    auto names = box.cornerNames();
    REQUIRE(names.size() == 8);
    for (const auto& n : names) {
        auto p = box.findCorner(n);
        REQUIRE(p.has_value());
        CHECK(std::abs(std::abs(p->X()) - 5) < 1e-9);
        CHECK(std::abs(std::abs(p->Y()) - 10) < 1e-9);
    }
    std::vector<std::string> sorted = names;
    std::sort(sorted.begin(), sorted.end());
    CHECK(std::unique(sorted.begin(), sorted.end()) == sorted.end());
}

namespace {
TopoDS_Edge straight(double x0, double y0, double z0, double x1, double y1, double z1) {
    return BRepBuilderAPI_MakeEdge(gp_Pnt(x0, y0, z0), gp_Pnt(x1, y1, z1));
}
}  // namespace

TEST_CASE("a sweep along a straight path is a prism") {
    auto path = pathFromEdges({straight(5, 5, 0, 5, 5, 30)});
    NamedShape s = sweep(1, top, rectangle(10, 10), {{{1, 2, 3, 4}, 5, 5}}, path);
    CHECK(volume(s) == Catch::Approx(3000).epsilon(1e-6));
    auto names = s.faceNames();
    CHECK(std::count(names.begin(), names.end(), "F1.s1") == 1);
    CHECK(std::count(names.begin(), names.end(), "F1.end") == 1);
}

TEST_CASE("paths have to be one chain") {
    CHECK_THROWS(pathFromEdges({straight(0, 0, 0, 10, 0, 0), straight(20, 0, 0, 30, 0, 0)}));
    // Out of order is fine.
    CHECK_NOTHROW(pathFromEdges({straight(10, 0, 0, 10, 10, 0), straight(0, 0, 0, 10, 0, 0)}));
}

TEST_CASE("pipes, solid and hollow") {
    const double pi = 3.14159265358979;
    auto path = pathFromEdges({straight(0, 0, 0, 0, 0, 50)});
    CHECK(volume(pipe(1, path, 10, 0)) == Catch::Approx(pi * 25 * 50).epsilon(1e-6));
    CHECK(volume(pipe(1, path, 10, 6)) == Catch::Approx(pi * 16 * 50).epsilon(1e-6));
    // Round a corner.
    auto bent = pathFromEdges({straight(0, 0, 0, 0, 0, 30), straight(0, 0, 30, 30, 0, 30)});
    CHECK_NOTHROW(pipe(1, bent, 4, 0));
}

TEST_CASE("a coil's volume is its wire's section times its length") {
    const double pi = 3.14159265358979;
    NamedShape c = coil(1, top, 0, 0, 20, 5, 3, 2, false);
    double length = 3 * std::hypot(pi * 20, 5);
    CHECK(volume(c) == Catch::Approx(pi * 1 * length).epsilon(0.02));
    CHECK(volume(coil(1, top, 0, 0, 20, 5, 2, 2, true)) == Catch::Approx(4 * 2 * std::hypot(pi * 20, 5)).epsilon(0.02));
    CHECK_THROWS(coil(1, top, 0, 0, 20, 1, 3, 2, false));
}

TEST_CASE("threads cut into a shaft and into a hole") {
    NamedShape shaft = primitive(1, top, Primitive::Cylinder, 0, 0, 10, 20, 0);
    double before = volume(shaft);
    NamedShape threaded = thread(2, shaft, "F1.side", 1.5);
    double after = volume(threaded);
    CHECK(after < before * 0.95);
    CHECK(after > before * 0.75);
    auto names = threaded.faceNames();
    CHECK(std::any_of(names.begin(), names.end(), [](const std::string& n) { return n.rfind("F2.t", 0) == 0; }));

    NamedShape block = combine(5, primitive(3, top, Primitive::Box, 0, 0, 20, 20, 10), primitive(4, top, Primitive::Cylinder, 0, 0, 8, 10, 0), Combine::Cut);
    double solid = volume(block);
    NamedShape tapped = thread(6, block, "F4.side", 1.25);
    CHECK(volume(tapped) < solid);
    CHECK(volume(tapped) > solid * 0.9);
    CHECK_THROWS(thread(7, block, "F3.end", 1.25));
}

TEST_CASE("moving a hole's face in widens it, and a shaft's narrows it") {
    const double pi = 3.14159265358979;
    NamedShape block = combine(5, primitive(3, top, Primitive::Box, 0, 0, 20, 20, 10), primitive(4, top, Primitive::Cylinder, 0, 0, 8, 10, 0), Combine::Cut);
    NamedShape wider = offsetFaces(6, block, {"F4.side"}, -0.5);
    CHECK(volume(wider) == Catch::Approx(volume(block) - pi * (4.5 * 4.5 - 16) * 10).epsilon(1e-4));
    NamedShape shaft = primitive(1, top, Primitive::Cylinder, 0, 0, 10, 20, 0);
    NamedShape thinner = offsetFaces(2, shaft, {"F1.side"}, -0.5);
    CHECK(volume(thinner) == Catch::Approx(pi * 4.5 * 4.5 * 20).epsilon(1e-4));
}

TEST_CASE("a threaded shaft and an eased threaded hole round it don't overlap") {
    NamedShape shaft = primitive(1, top, Primitive::Cylinder, 0, 0, 54, 12, 0);
    NamedShape neck = thread(2, shaft, "F1.side", 3);
    NamedShape ring = combine(5, primitive(3, top, Primitive::Cylinder, 0, 0, 60, 12, 0), primitive(4, top, Primitive::Cylinder, 0, 0, 54, 12, 0), Combine::Cut);
    NamedShape eased = offsetFaces(6, ring, {"F4.side"}, -0.3);
    NamedShape lid = thread(7, eased, "F4.side", 3);
    INFO("neck in ring " << overlapVolume(neck, ring) << ", eased " << overlapVolume(neck, eased) << ", lid " << overlapVolume(neck, lid));
    CHECK(overlapVolume(neck, lid) < 1e-6);
}

TEST_CASE("a jar's threaded neck and its eased threaded lid don't overlap") {
    // The jar as the app makes it: a half profile revolved, shelled open at the neck.
    gp_Ax3 front(gp_Pnt(0, 0, 0), gp_Dir(0, -1, 0), gp_Dir(1, 0, 0));
    std::vector<SketchCurve> profile = {line(1, 0, 0, 30, 0), line(2, 30, 0, 30, 50), line(3, 30, 50, 27, 50),
                                        line(4, 27, 50, 27, 62), line(5, 27, 62, 0, 62), line(6, 0, 62, 0, 0)};
    NamedShape solid = revolve(1, front, profile, {{{1, 2, 3, 4, 5, 6}, 15, 31}}, 0, 0, 0, 1, 2 * M_PI);
    // Faces by where they are.
    auto find = [](const NamedShape& b, const std::function<bool(const BRepAdaptor_Surface&, const Bnd_Box&)>& is) {
        for (const auto& n : b.faceNames())
            for (const auto& f : b.findFaces(n)) {
                BRepAdaptor_Surface s(f);
                Bnd_Box box;
                BRepBndLib::Add(f, box);
                if (is(s, box)) return n;
            }
        return std::string();
    };
    auto zRange = [](const Bnd_Box& b, double lo, double hi) {
        double x0, y0, z0, x1, y1, z1;
        b.Get(x0, y0, z0, x1, y1, z1);
        return std::abs(z0 - lo) < 0.01 && std::abs(z1 - hi) < 0.01;
    };
    std::string top = find(solid, [&](auto& s, auto& b) { return s.GetType() == GeomAbs_Plane && zRange(b, 62, 62); });
    REQUIRE(!top.empty());
    NamedShape jar = shell(2, solid, {top}, 2);
    std::string neck = find(jar, [&](auto& s, auto& b) { return s.GetType() == GeomAbs_Cylinder && std::abs(s.Cylinder().Radius() - 27) < 1e-6 && zRange(b, 50, 62); });
    REQUIRE(!neck.empty());
    NamedShape threadedJar = thread(3, jar, neck, 3);
    // The lid: a cylinder on the shoulder with a bore, eased, threaded.
    gp_Ax3 shoulder(gp_Pnt(0, 0, 50), gp::DZ(), gp::DX());
    NamedShape cap = primitive(4, shoulder, Primitive::Cylinder, 0, 0, 60, 14, 0);
    NamedShape bored = combine(6, cap, primitive(5, shoulder, Primitive::Cylinder, 0, 0, 54, 12, 0), Combine::Cut);
    NamedShape lid = thread(8, bored, "F5.side", 3, 0.3);
    INFO("jar/lid " << overlapVolume(threadedJar, lid) << ", plain jar/lid " << overlapVolume(jar, lid));
    CHECK(overlapVolume(threadedJar, lid) < 1e-3);
    CHECK(overlapVolume(jar, lid) < 1e-3);
    // Made at the size for a nut, the lid's ridges sit in the neck's grooves.
    NamedShape nutBore = combine(12, cap, primitive(11, shoulder, Primitive::Cylinder, 0, 0, 54 - 1.0825 * 3, 12, 0), Combine::Cut);
    NamedShape nut = thread(13, nutBore, "F11.side", 3, 0.2);
    INFO("meshing " << overlapVolume(threadedJar, nut));
    CHECK(overlapVolume(threadedJar, nut) < 1e-3);
    CHECK(overlapVolume(threadedJar, thread(14, nutBore, "F11.side", 3)) < 1e-3);
    // The eased bore keeps its name, now 0.3 wider.
    BRepAdaptor_Surface bore(lid.findFaces("F5.side").at(0));
    CHECK(bore.Cylinder().Radius() == Catch::Approx(27.3));
    // A shaft with clearance gets thinner.
    NamedShape rod = thread(11, primitive(9, gp_Ax3(gp::XOY()), Primitive::Cylinder, 0, 0, 10, 20, 0), "F9.side", 1.5, 0.2);
    BRepAdaptor_Surface outside(rod.findFaces("F9.side").at(0));
    CHECK(outside.Cylinder().Radius() == Catch::Approx(4.8));
}

TEST_CASE("a loft between two squares is a box") {
    gp_Ax3 up(gp_Pnt(0, 0, 20), gp::DZ(), gp::DX());
    LoftProfile low{top, rectangle(10, 10), {{1, 2, 3, 4}, 5, 5}};
    LoftProfile high{up, rectangle(10, 10), {{1, 2, 3, 4}, 5, 5}};
    NamedShape box = loft(1, {low, high}, true);
    CHECK(volume(box) == Catch::Approx(2000).epsilon(1e-6));
    auto names = box.faceNames();
    CHECK(std::count(names.begin(), names.end(), "F1.start") == 1);
    CHECK(std::count(names.begin(), names.end(), "F1.s2") == 1);
    CHECK_THROWS(loft(1, {low}, false));
}

TEST_CASE("a loft can twist and follow a guide") {
    gp_Ax3 up(gp_Pnt(0, 0, 20), gp::DZ(), gp::DX());
    LoftProfile low{top, rectangle(10, 10), {{1, 2, 3, 4}, 5, 5}};
    LoftProfile high{up, rectangle(10, 10), {{1, 2, 3, 4}, 5, 5}};
    // A quarter of a right angle's turn: the top square's corners reach out past the bottom's.
    NamedShape twisted = loft(1, {low, high}, false, M_PI / 4);
    auto b = bounds(twisted);
    CHECK(b[3] == Catch::Approx(5 + 5 * std::sqrt(2.0)).margin(0.05));
    CHECK(volume(twisted) < 2000);
    CHECK(volume(twisted) > 1500);
    // A guide bulging out beside the right side: the middle swells to touch it.
    Handle(TColgp_HArray1OfPnt) pts = new TColgp_HArray1OfPnt(1, 3);
    pts->SetValue(1, gp_Pnt(10, 5, 0));
    pts->SetValue(2, gp_Pnt(13, 5, 10));
    pts->SetValue(3, gp_Pnt(10, 5, 20));
    GeomAPI_Interpolate through(pts, false, 1e-7);
    through.Perform();
    TopoDS_Wire guide = BRepBuilderAPI_MakeWire(BRepBuilderAPI_MakeEdge(through.Curve()).Edge()).Wire();
    NamedShape guided = loft(2, {low, high}, false, 0, &guide);
    CHECK(volume(guided) > 3000);
}

TEST_CASE("gears mesh at their pitch circles") {
    // Module 2, 20 teeth: 40 mm across the pitch circle, 44 across the tips.
    NamedShape a = gear(1, top, 0, 0, 0, 2, 20, 20 * M_PI / 180, 10, 0, false, 0, 0.1);
    auto b = bounds(a);
    CHECK(b[3] == Catch::Approx(22).margin(0.05));
    CHECK(volume(a) == Catch::Approx(M_PI * 20 * 20 * 10).epsilon(0.08));
    // 30 teeth 50 mm away, turned so a gap faces the first's tooth: they don't touch.
    auto meshed = [&](double turn) {
        gp_Ax3 at(gp_Pnt(50, 0, 0), gp::DZ(), gp_Dir(std::cos(turn), std::sin(turn), 0));
        NamedShape other = gear(2, at, 0, 0, 0, 2, 30, 20 * M_PI / 180, 10, 0, false, 0, 0.1);
        GProp_GProps props;
        BRepGProp::VolumeProperties(BRepAlgoAPI_Common(a.shape, other.shape).Shape(), props);
        return props.Mass();
    };
    CHECK(meshed(M_PI / 30) < 0.01);
    CHECK(meshed(0) > 5);
    // Helical and herringbone teeth have the same volume; a bore takes its cylinder out.
    double spur = volume(a);
    CHECK(volume(gear(3, top, 0, 0, 0, 2, 20, 20 * M_PI / 180, 10, 20 * M_PI / 180, false, 0, 0.1)) == Catch::Approx(spur).epsilon(0.01));
    CHECK(volume(gear(4, top, 0, 0, 0, 2, 20, 20 * M_PI / 180, 10, 20 * M_PI / 180, true, 0, 0.1)) == Catch::Approx(spur).epsilon(0.01));
    CHECK(volume(gear(5, top, 0, 0, 0, 2, 20, 20 * M_PI / 180, 10, 0, false, 8, 0.1)) == Catch::Approx(spur - M_PI * 16 * 10).epsilon(0.001));
    CHECK_THROWS(gear(6, top, 0, 0, 0, 2, 20, 20 * M_PI / 180, 10, 0, false, 40, 0));
    // Helical gears mesh with the other hand of helix, all the way up.
    const double h = 20 * M_PI / 180;
    for (bool herringbone : {false, true}) {
        NamedShape c = gear(7, top, 0, 0, 0, 2, 20, 20 * M_PI / 180, 10, h, herringbone, 0, 0.1);
        NamedShape d = gear(8, top, 50, 0, M_PI - M_PI / 30, 2, 30, 20 * M_PI / 180, 10, -h, herringbone, 0, 0.1);
        GProp_GProps props;
        BRepGProp::VolumeProperties(BRepAlgoAPI_Common(c.shape, d.shape).Shape(), props);
        CHECK(props.Mass() < 0.05);
    }
}

TEST_CASE("fasteners stand on their seat with the thread's face named") {
    NamedShape screw = fastener(1, top, Fastener::SocketCap, 3, 10, 5.5, 3, 2.5, 0);
    auto b = bounds(screw);
    CHECK(b[2] == Catch::Approx(-10).margin(1e-3));
    CHECK(b[5] == Catch::Approx(3).margin(1e-3));
    CHECK(has(screw.faceNames(), "F1.thread"));
    double hexArea = std::sqrt(3.0) / 2 * 2.5 * 2.5;
    CHECK(volume(screw) == Catch::Approx(M_PI * 1.5 * 1.5 * 10 + M_PI * 2.75 * 2.75 * 3 - hexArea * 1.8).epsilon(1e-3));
    NamedShape nut = fastener(2, top, Fastener::Nut, 3, 0, 5.5, 2.4, 0, 0);
    CHECK(volume(nut) == Catch::Approx((std::sqrt(3.0) / 2 * 5.5 * 5.5 - M_PI * 1.5 * 1.5) * 2.4).epsilon(1e-3));
    CHECK(has(nut.faceNames(), "F2.thread"));
    // A countersunk screw's head is flush with the seat.
    NamedShape flat = fastener(3, top, Fastener::Countersunk, 3, 10, 6, 1.7, 2, M_PI / 2);
    b = bounds(flat);
    CHECK(b[5] == Catch::Approx(0).margin(1e-3));
    CHECK(b[2] == Catch::Approx(-10).margin(1e-3));
    NamedShape washer = fastener(4, top, Fastener::Washer, 3.2, 0, 7, 0.5, 0, 0);
    CHECK(volume(washer) == Catch::Approx(M_PI * (3.5 * 3.5 - 1.6 * 1.6) * 0.5).epsilon(1e-3));
    CHECK_THROWS(fastener(5, top, Fastener::SocketCap, 3, 0, 5.5, 3, 2.5, 0));
}

TEST_CASE("open lines make surfaces, and faces can be copied out") {
    auto area = [](const NamedShape& s) {
        GProp_GProps props;
        BRepGProp::SurfaceProperties(s.shape, props);
        return props.Mass();
    };
    // An L of two lines pushed 10 out: two faces, named by their lines.
    NamedShape l = surfaceFromLines(1, top, {line(1, 0, 0, 20, 0), line(2, 20, 0, 20, 5)}, false, 10, 0, 0, 0, 0, 0, 0);
    CHECK(area(l) == Catch::Approx(25 * 10).epsilon(1e-6));
    CHECK(has(l.faceNames(), "F1.s1"));
    CHECK(has(l.faceNames(), "F1.s2"));
    // A sheet, not a solid.
    CHECK(!TopExp_Explorer(l.shape, TopAbs_SOLID).More());
    // A line 5 from an axis turned all the way round: a tube's side.
    NamedShape tube = surfaceFromLines(2, top, {line(1, 5, 0, 5, 10)}, true, 0, 0, 0, 0, 0, 1, 2 * M_PI);
    CHECK(area(tube) == Catch::Approx(2 * M_PI * 5 * 10).epsilon(1e-6));
    CHECK_THROWS(surfaceFromLines(3, top, {line(1, 0, 0, 1, 0)}, false, 0, 0, 0, 0, 0, 0, 0));
    // A box's top copied 3 up.
    NamedShape box = primitive(4, top, Primitive::Box, 0, 0, 10, 20, 30);
    NamedShape lid = offsetSurface(5, box, {"F4.end"}, 3);
    CHECK(area(lid) == Catch::Approx(200).epsilon(1e-6));
    CHECK(bounds(lid)[2] == Catch::Approx(33).margin(1e-6));
    CHECK_THROWS(offsetSurface(6, box, {"F9.nope"}, 3));
}

TEST_CASE("pressing and pulling a flat face keeps its name") {
    NamedShape box = primitive(1, top, Primitive::Box, 0, 0, 10, 20, 30);
    NamedShape pulled = offsetFaces(2, box, {"F1.end"}, 5);
    CHECK(volume(pulled) == Catch::Approx(7000).epsilon(1e-6));
    auto names = pulled.faceNames();
    CHECK(std::count(names.begin(), names.end(), "F1.end") == 1);
    NamedShape pushed = offsetFaces(3, box, {"F1.end"}, -5);
    CHECK(volume(pushed) == Catch::Approx(5000).epsilon(1e-6));
    names = pushed.faceNames();
    CHECK(std::count(names.begin(), names.end(), "F1.end") == 1);
    CHECK_THROWS(offsetFaces(4, box, {"F1.end"}, 0));
}

TEST_CASE("deleting a hole's faces fills it in") {
    NamedShape box = primitive(1, top, Primitive::Box, 0, 0, 20, 20, 10);
    NamedShape drilled = combine(3, box, primitive(2, top, Primitive::Cylinder, 0, 0, 6, 10, 0), Combine::Cut);
    REQUIRE(volume(drilled) < 4000);
    NamedShape filled = deleteFaces(4, drilled, {"F2.side"});
    CHECK(volume(filled) == Catch::Approx(4000).epsilon(1e-6));
}

TEST_CASE("variable and chord fillets") {
    const double pi = 3.14159265358979;
    NamedShape box = primitive(1, top, Primitive::Box, 0, 0, 20, 20, 20);
    std::string edge;
    for (const auto& e : box.edgeNames()) if (e.find("F1.end") != std::string::npos) { edge = e; break; }
    REQUIRE(!edge.empty());
    NamedShape varied = fillet(2, box, {edge}, FilletKind::Variable, 1, 3);
    CHECK(volume(varied) < 8000);
    CHECK(volume(varied) > 8000 - (9 - pi * 9 / 4) * 20);
    // A square edge's chord of 2 is a radius of 2 / (2 sin 45°).
    NamedShape chord = fillet(3, box, {edge}, FilletKind::Chord, 2, 0);
    double r = 2 / (2 * std::sin(pi / 4));
    CHECK(volume(chord) == Catch::Approx(8000 - (r * r - pi * r * r / 4) * 20).epsilon(1e-6));
}

TEST_CASE("places along a path, spread evenly or spaced") {
    auto path = pathFromEdges({straight(0, 0, 0, 100, 0, 0)});
    auto even = pathPlaces(path, 5, 0, false);
    REQUIRE(even.size() == 5);
    CHECK(even[0][3] == Catch::Approx(0).margin(1e-9));
    CHECK(even[2][3] == Catch::Approx(50));
    CHECK(even[4][3] == Catch::Approx(100));
    auto spaced = pathPlaces(path, 3, 10, false);
    CHECK(spaced[2][3] == Catch::Approx(20));
    CHECK_THROWS(pathPlaces(path, 3, 60, false));
    // From the far end back.
    auto back = pathPlaces(path, 3, 10, false, true);
    CHECK(back[0][3] == Catch::Approx(0).margin(1e-9));
    CHECK(back[2][3] == Catch::Approx(-20));
    // Round a corner, turned to follow: the last copy faces up the second leg.
    auto bent = pathFromEdges({straight(0, 0, 0, 10, 0, 0), straight(10, 0, 0, 10, 10, 0)});
    auto turned = pathPlaces(bent, 2, 0, true);
    CHECK(turned[1][0] == Catch::Approx(0).margin(1e-9));  // x goes to y: cos 90°
    CHECK(turned[1][4] == Catch::Approx(1));
}

TEST_CASE("a rib grows down to the body and a web out of its plane") {
    NamedShape box = extrude(1, top, rectangle(40, 40), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    // Standing across the middle of the box, sketch y pointing down: the line is 20 above the top.
    gp_Ax3 across(gp_Pnt(0, 20, 0), gp_Dir(0, 1, 0), gp_Dir(1, 0, 0));
    std::vector<SketchCurve> above = {line(1, 5, -30, 35, -30)};
    NamedShape ribbed = rib(2, box, across, above, 2, false, false);
    CHECK(volume(ribbed) == Catch::Approx(16000 + 2 * 30 * 20).epsilon(1e-6));
    CHECK(has(ribbed.faceNames(), "F2.w0"));
    // Flipped away from the body, it grows the other way instead.
    CHECK(volume(rib(2, box, across, above, 2, true, false)) == Catch::Approx(volume(ribbed)).epsilon(1e-6));
    // A web from a plane 30 up, facing down, grows to the top face.
    gp_Ax3 high(gp_Pnt(0, 0, 30), gp_Dir(0, 0, -1), gp_Dir(1, 0, 0));
    NamedShape webbed = rib(3, box, high, {line(1, 5, -20, 35, -20)}, 2, false, true);
    CHECK(volume(webbed) == Catch::Approx(16000 + 30 * 2 * 20).epsilon(1e-4));
}

TEST_CASE("surfaces: patch, stitch, thicken and trim") {
    auto area = [](const NamedShape& s) {
        GProp_GProps props;
        BRepGProp::SurfaceProperties(s.shape, props);
        return props.Mass();
    };
    NamedShape sheet = patch(1, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}});
    CHECK(area(sheet) == Catch::Approx(800));
    CHECK(has(sheet.faceNames(), "F1.a0"));
    CHECK(volume(thicken(2, sheet, 2, false)) == Catch::Approx(1600));
    CHECK(volume(thicken(2, sheet, 2, true)) == Catch::Approx(1600));
    // Cut across the middle, the sheet is two.
    CHECK(split(3, sheet, gp_Pnt(20, 0, 0), gp_Dir(1, 0, 0)).size() == 2);

    // A box's top filled from its edges, and its faces sewn back into a solid.
    NamedShape box = extrude(4, top, rectangle(40, 20), {{{1, 2, 3, 4}, 5, 5}}, 10, 0);
    std::vector<std::string> rim;
    for (const auto& e : box.edgeNames()) if (e.find("F4.end") != std::string::npos) rim.push_back(e);
    REQUIRE(rim.size() == 4);
    CHECK(area(patchEdges(5, box, rim)) == Catch::Approx(800).epsilon(1e-3));
    std::vector<NamedShape> faces;
    for (TopExp_Explorer f(box.shape, TopAbs_FACE); f.More(); f.Next()) {
        NamedShape one;
        one.shape = f.Current();
        one.names.Bind(f.Current(), box.names.Find(f.Current()));
        faces.push_back(one);
    }
    NamedShape sewn = stitch(6, faces);
    CHECK(volume(sewn) == Catch::Approx(8000));
    CHECK(has(sewn.faceNames(), "F4.end"));
}

TEST_CASE("areas are raised from and sunk into a round face") {
    NamedShape rod = extrude(1, top, {circle(1, 0, 0, 10)}, {{{1}, 0, 0}}, 30, 0);
    std::string side;
    for (const auto& f : rod.faceNames()) if (f != "F1.start" && f != "F1.end") side = f;
    // Looking at the rod from in front, a 4 by 4 square halfway up.
    gp_Ax3 front(gp_Pnt(0, -20, 0), gp_Dir(0, 1, 0), gp_Dir(1, 0, 0));
    std::vector<SketchCurve> square = {line(1, -2, -13, 2, -13), line(2, 2, -13, 2, -17), line(3, 2, -17, -2, -17), line(4, -2, -17, -2, -13)};
    const double before = volume(rod);
    NamedShape raised = emboss(2, rod, side, front, square, {{{1, 2, 3, 4}, 0, -15}}, 1, false);
    // Close to 4 x 4 x 1, a little more out where the face curves away.
    CHECK(volume(raised) - before > 15);
    CHECK(volume(raised) - before < 18);
    NamedShape sunk = emboss(3, rod, side, front, square, {{{1, 2, 3, 4}, 0, -15}}, 1, true);
    CHECK(before - volume(sunk) > 14);
    CHECK(before - volume(sunk) < 17);
    CHECK_THROWS(emboss(4, rod, "F1.end", front, square, {{{1, 2, 3, 4}, 0, -15}}, 1, false));
}

TEST_CASE("a coil on a cylinder's side cuts a groove") {
    // The coil's middle on the cylinder's face: half the wire inside.
    NamedShape cyl = primitive(1, top, Primitive::Cylinder, 0, 0, 30, 15, 0);
    NamedShape c = coil(2, top, 0, 0, 30, 60, 0.3, 1.5, false);
    double o = overlapVolume(cyl, c);
    CHECK(o > 15);
    NamedShape cut = combine(3, cyl, c, Combine::Cut);
    CHECK(volume(cut) == Catch::Approx(volume(cyl) - o).epsilon(1e-6));
}

TEST_CASE("an open line with a thin wall extrudes as a wall along it") {
    // A 20 long line, wall 2 thick with round ends, 10 high.
    NamedShape wall = extrude(1, top, {line(1, 0, 0, 20, 0)}, {}, 10, 0, 0, 2);
    CHECK(volume(wall) == Catch::Approx((20 * 2 + M_PI) * 10).epsilon(1e-6));
    CHECK(has(wall.faceNames(), "F1.end"));
    // A clip: most of a circle with a flat foot off each end.
    const double a0 = -52.5 * M_PI / 180, a1 = 232.5 * M_PI / 180, r = 6;
    SketchCurve arc;
    arc.kind = SketchCurve::Arc; arc.id = 1; arc.r = r; arc.a0 = a0; arc.a1 = a1;
    double ex = r * std::cos(a0), ey = r * std::sin(a0);
    NamedShape clip = extrude(2, top, {arc, line(2, ex, ey, ex + 8, ey), line(3, -ex, ey, -ex - 8, ey)}, {}, 10, 0, 0, 1.5);
    double length = r * (a1 - a0) + 16;
    // Less a little where the feet meet the arc at an angle.
    CHECK(volume(clip) == Catch::Approx((length * 1.5 + M_PI * 0.75 * 0.75) * 10).epsilon(0.03));
}

TEST_CASE("a loft along a guide is round where its areas are, and light to draw") {
    // Two circles 40 apart and a guide bulging from 10 out to 18 between them, as a sketch's spline gives it: a vase.
    gp_Ax3 up(gp_Pnt(0, 0, 40), gp::DZ(), gp::DX());
    LoftProfile low{top, {circle(1, 0, 0, 10)}, {{1}, 0, 0}};
    LoftProfile high{up, {circle(1, 0, 0, 10)}, {{1}, 0, 0}};
    // On the Front plane, x across and z up.
    gp_Ax3 front(gp::Origin(), gp_Dir(0, -1, 0), gp::DX());
    auto bezier = [](double x1, double y1, double cx1, double cy1, double cx2, double cy2, double x2, double y2) {
        SketchCurve c;
        c.kind = SketchCurve::Bezier;
        c.id = 1;
        c.x1 = x1; c.y1 = y1; c.cx1 = cx1; c.cy1 = cy1; c.cx2 = cx2; c.cy2 = cy2; c.x2 = x2; c.y2 = y2;
        return c;
    };
    TopoDS_Wire g = pathFromSketch(front, {bezier(10, 0, 10 + 4.0 / 3, 10.0 / 3, 18, 40.0 / 3, 18, 20),
                                           bezier(18, 20, 18, 80.0 / 3, 10 + 4.0 / 3, 110.0 / 3, 10, 40)});
    NamedShape vase = loft(1, {low, high}, false, 0, &g);
    // The volume of the solid of revolution of the guide.
    CHECK(volume(vase) == Catch::Approx(28067).epsilon(0.003));
    Bnd_Box box;
    BRepBndLib::AddOptimal(vase.shape, box, false, false);
    double x0, y0, z0, x1, y1, z1;
    box.Get(x0, y0, z0, x1, y1, z1);
    CHECK(x1 == Catch::Approx(18).margin(0.1));
    CHECK(y0 == Catch::Approx(-18).margin(0.1));
    CHECK(z1 == Catch::Approx(40).margin(0.01));
    // As finely as the display draws it, a few thousand triangles.
    BRepMesh_IncrementalMesh(vase.shape, 0.05, false, 0.3, true);
    int triangles = 0;
    for (TopExp_Explorer f(vase.shape, TopAbs_FACE); f.More(); f.Next()) {
        TopLoc_Location loc;
        auto t = BRep_Tool::Triangulation(TopoDS::Face(f.Current()), loc);
        if (!t.IsNull()) triangles += t->NbTriangles();
    }
    CHECK(triangles < 10000);
}

TEST_CASE("a face replaced by another grows or cuts the body to meet it") {
    NamedShape box = primitive(1, top, Primitive::Box, 0, 0, 10, 20, 30);
    // A flat face higher up, off to one side: the box grows up to it.
    NamedShape high = primitive(2, top, Primitive::Box, 50, 0, 5, 5, 40);
    NamedShape grown = replaceFaces(3, box, {"F1.end"}, high, "F2.end");
    CHECK(volume(grown) == Catch::Approx(10 * 20 * 40).epsilon(1e-6));
    CHECK(bounds(grown)[5] == Catch::Approx(40).margin(1e-6));
    // Lower down: it's cut back.
    NamedShape low = primitive(4, top, Primitive::Box, 50, 0, 5, 5, 12);
    NamedShape cut = replaceFaces(5, box, {"F1.end"}, low, "F4.end");
    CHECK(volume(cut) == Catch::Approx(10 * 20 * 12).epsilon(1e-6));
    auto names = cut.faceNames();
    CHECK(std::count(names.begin(), names.end(), "F5.r") == 1);
    // A tilted face crossing the top: grown on one side and cut on the other, the same volume on average.
    gp_Ax3 tilted(gp_Pnt(0, 0, 30), gp_Dir(0.2, 0, 1), gp_Dir(1, 0, -0.2));
    NamedShape slope = primitive(6, tilted, Primitive::Box, 60, 0, 5, 5, 5);
    NamedShape sloped = replaceFaces(7, box, {"F1.end"}, slope, "F6.start");
    CHECK(volume(sloped) == Catch::Approx(10 * 20 * 30).epsilon(1e-4));
    CHECK(bounds(sloped)[5] == Catch::Approx(31).margin(1e-3));
    // The inside of a round bar lying across above it: the top becomes a curve, without the bar's middle.
    gp_Ax3 front(gp::Origin(), gp_Dir(0, -1, 0), gp::DX());
    NamedShape bar = primitive(8, front, Primitive::Cylinder, 0, 80, 80, 5, 0);
    NamedShape curved = replaceFaces(9, box, {"F1.end"}, bar, "F8.side");
    // Highest at the corners, 5 out from the middle, under a bar of radius 40 whose middle is 80 up.
    CHECK(bounds(curved)[5] == Catch::Approx(80 - std::sqrt(1600.0 - 25)).margin(0.01));
    CHECK(volume(curved) < 10 * 20 * 41);
    CHECK(volume(curved) > 10 * 20 * 40);
    // A bar low enough that its far side passes under the box too: only the near side counts, the bottom stays.
    NamedShape low_bar = primitive(12, front, Primitive::Cylinder, 0, -20, 120, 5, 0);
    NamedShape arched = replaceFaces(13, box, {"F1.end"}, low_bar, "F12.side");
    CHECK(bounds(arched)[2] == Catch::Approx(0).margin(1e-6));
    CHECK(bounds(arched)[5] == Catch::Approx(40).margin(0.01));
    CHECK_THROWS(replaceFaces(11, box, {"F1.end"}, high, "F9.nope"));
}

TEST_CASE("post round and sheet bends make closed profiles") {
    auto arc = [](int id, double x, double y, double r, double start, double end) {
        SketchCurve c = circle(id, x, y, r);
        c.kind = SketchCurve::Arc;
        c.a0 = start;
        c.a1 = end;
        return c;
    };
    gp_Ax3 front(gp::Origin(), gp_Dir(0, -1, 0), gp::DX());
    std::vector<SketchCurve> post = {
        line(1, 0, 0, 4, 0), arc(2, 4, .5, .5, M_PI, 1.5 * M_PI),
        line(3, 3.5, .5, 3.5, 8), line(4, 3.5, 8, 1.7, 8), line(5, 1.7, 8, 1.7, 4),
        line(6, 1.7, 4, 0, 4), line(7, 0, 4, 0, 0),
    };
    auto boss = revolve(8, front, post, {{{1,2,3,4,5,6,7}, 2.6, 4}}, 0, 0, 0, 1, 2 * M_PI);
    REQUIRE(volume(boss) > M_PI * (3.5 * 3.5 * 8 - 1.7 * 1.7 * 4));
    auto sheet = extrude(9, top, rectangle(60, 100), {{{1,2,3,4}, 30, 25}}, 1.5, 0);
    for (int sign : {-1, 1}) {
        double x = sign < 0 ? 0 : 60;
        double start = sign < 0 ? -M_PI : -M_PI / 2;
        double u = x + sign * 2, v = x + sign * 3.5;
        std::vector<SketchCurve> bend = {
            line(1, x, 0, x, 1.5), arc(2, x, 3.5, 2, start, start + M_PI / 2),
            line(3, u, 3.5, u, 18.5), arc(4, x, 3.5, 3.5, start, start + M_PI / 2),
            line(5, v, 3.5, v, 18.5), line(6, u, 18.5, v, 18.5),
        };
        auto flange = extrude(9, front, bend, {{{1,2,3,4,5,6}, x + sign * 2, 1.5}}, 0, 100);
        sheet = combine(9, sheet, flange, Combine::Join);
    }
    REQUIRE(volume(sheet) == Catch::Approx(150 * (90 + 2.75 * M_PI)));
}
