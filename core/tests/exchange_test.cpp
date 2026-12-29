#include <catch2/catch_approx.hpp>
#include <catch2/catch_test_macros.hpp>

#include "io/exchange.h"

using namespace pm;

TEST_CASE("STEP and IGES round trips keep the solid") {
    Solid box = Solid::box(30, 20, 10).filletAllEdges(1.5);
    for (SolidFormat f : {SolidFormat::Step, SolidFormat::Iges}) {
        Solid back = readSolid(writeSolid(box, f), f);
        CHECK(back.volume() == Catch::Approx(box.volume()).epsilon(1e-4));
    }
}

TEST_CASE("a file that isn't STEP is refused") {
    std::string junk = "not a step file";
    CHECK_THROWS(readSolid(std::vector<uint8_t>(junk.begin(), junk.end()), SolidFormat::Step));
}

#include "io/mesh_formats.h"
#include <BRepTools.hxx>
#include <sstream>

TEST_CASE("FCStd reads embedded solids and skips hidden steps") {
    std::ostringstream brep;
    BRepTools::Write(Solid::box(10, 20, 30).shape(), brep);
    std::string xml = R"(<Document><ObjectData>
        <Object><Property name="Shape"><Part file="old.brp"/></Property>
        <Property name="Visibility"><Bool value="false"/></Property></Object>
        <Object name="Body"><Property name="Shape"><Part file="new.brp"/></Property>
        <Property name="Tip"><Link value="Pad"/></Property></Object>
        <Object name="Pad"><Property name="Shape"><Part file="pad.brp"/></Property></Object>
        </ObjectData></Document>)";
    auto document = zipFiles({{"Document.xml", xml}, {"old.brp", brep.str()}, {"new.brp", brep.str()}, {"pad.brp", brep.str()}});
    CHECK(readDocument(document).volume() == Catch::Approx(6000));
    CHECK_THROWS(readDocument(zipFiles({{"Document.xml", xml}})));
}
