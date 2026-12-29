#pragma once

#include <array>

#include <chrono>
#include <cstdint>
#include <memory>
#include <functional>
#include <vector>

#include "display/display_mesh.h"

namespace pm {

class Sculpt;

/** What a tap landed on. */
struct Pick {
    enum Kind : uint8_t { None, Face, Edge, Vertex };
    Kind kind = None;
    uint32_t body = 0;
    uint32_t index = 0;  // The face, edge or corner number in that body's DisplayMesh.

    bool operator==(const Pick& o) const { return kind == o.kind && body == o.body && index == o.index; }
};

/**
 * A picture laid on a plane, to trace over: its pixels, RGBA from the top
 * row down, and its corners in order round from the bottom left (x, y, z
 * each), drawn [opacity] see-through.
 */
struct Canvas {
    std::shared_ptr<const std::vector<uint8_t>> rgba;
    int width = 0, height = 0;
    float corners[12] = {};
    float opacity = 0.5f;
};

/**
 * Draws bodies shaded with their edges, on OpenGL ES 3 (WebGL 2 has the same
 * calls), and finds what's under a point by drawing face and edge numbers into
 * an offscreen buffer. Every method runs on the GL thread.
 */
class Renderer {
public:
    /** The GL context is new: everything on the GPU has to be made again. */
    void surfaceCreated();
    void surfaceChanged(int width, int height);
    /** Draws a frame. True if it's moving and wants another frame soon. */
    bool draw();
    void presentation(int light, int background, bool edges) {
        light_ = light;
        background_ = background;
        outlines_ = edges;
    }
    void capture(bool transparent, std::vector<uint8_t>& pixels, std::vector<uint8_t>& white);

    /** Hides everything on the back side of a plane (ax + by + cz + d < 0), for a section view. Off when off is true. */
    void setClip(float a, float b, float c, float d, bool on) {
        clip_[0] = a; clip_[1] = b; clip_[2] = c; clip_[3] = d;
        clipping_ = on;
    }

    /**
     * Colours bodies to check them for printing: 0 off; 1 overhangs, faces
     * facing down more steeply than limit radians from straight down, above
     * the lowest point; 2 walls thinner than limit mm (needs
     * DisplayMesh::shade); 3 zebra stripes, limit of them; 4 curvature
     * (needs DisplayMesh::shade), full colour at radius limit mm; 5 draft
     * against the pull direction, too little under limit radians.
     */
    void setAnalysis(int mode, float limit) {
        analysis_ = mode;
        limit_ = limit;
    }
    /** The way a part is pulled out of its mould, for the draft check: a unit vector. */
    void setPull(float x, float y, float z) {
        pull_[0] = x;
        pull_[1] = y;
        pull_[2] = z;
    }

    /**
     * Shows a mesh being sculpted, smooth shaded with its mask, along with the
     * bodies; null stops. The renderer reads it while drawing, so the caller
     * holds the same lock round changes to it. refit frames it.
     */
    void setSculpt(Sculpt* sculpt, bool refit);
    /** How the mesh being sculpted looks: 0 clay, 1 stone, 2 porcelain, 3 terracotta; with or without its triangles drawn. */
    void setSculptLook(int look, bool wire) {
        sculptLook_ = look;
        sculptWire_ = wire;
    }

    /** Sketch areas are picked over any body in front of them, for picking sections inside a preview. */
    void setAreasFirst(bool on) { areasFirst_ = on; }

    /**
     * How much of each edge of the view panels cover, in pixels: left, top,
     * right, bottom. The model is centred and fitted in what's left, and the
     * view eases there over a few frames.
     */
    void setCovered(float left, float top, float right, float bottom) {
        coveredGoal_[0] = left; coveredGoal_[1] = top; coveredGoal_[2] = right; coveredGoal_[3] = bottom;
    }

    /** Screen pixels per density-independent pixel, for line widths. */
    void setDensity(float density) { density_ = density; }

    /** Replaces what's shown. Uploaded on the next draw. */
    /** The pictures to show on planes, in place of any before. Any thread, under the caller's lock. */
    void setCanvases(std::vector<Canvas> canvases);
    /** [preview] is a panel's preview: shown, but not framed if it grows, nor taken as the model's size for that. */
    void setBodies(std::vector<DisplayMesh> bodies, bool refit, bool preview = false);
    void setSelection(const std::vector<Pick>& selection);
    /** What the pointer is over, lit lighter than the selection; a Pick of None for nothing. True if it changed. */
    bool setHover(const Pick& hover);
    /** How many faces a shown body has. */
    uint32_t faceCount(uint32_t body) const { return body < bodies_.size() ? bodies_[body].faceCount : 0; }
    Pick pick(float x, float y);
    /**
     * What a tap at (x, y) means, looking [reach] dp round it for what's hard
     * to hit: a corner, then an edge, then the face under the point (or the
     * nearest one). Only picks [accept] allows count.
     */
    Pick pickNear(float x, float y, float reach, const std::function<bool(const Pick&)>& accept);
    /**
     * What's drawn in the box from (x0, y0) to (x1, y1), screen pixels: with
     * crossing, anything with some of it in the box; else only what's wholly
     * inside it, as far as it can be seen.
     */
    std::vector<Pick> pickBox(float x0, float y0, float x1, float y1, bool crossing);

    /** Turns the camera around the model, in screen pixels dragged. */
    void orbit(float dx, float dy);
    /** Slides the view, in screen pixels dragged. */
    void pan(float dx, float dy);
    /** Zooms by a factor; above 1 moves closer. */
    void zoom(float factor);
    /** Zooms by a factor towards the point under (x, y) on screen, which stays where it is. */
    void zoomAt(float factor, float x, float y);
    /** Frames the whole model again, smoothly. */
    void fit();
    /** Turns smoothly to look from a direction, in radians: yaw round Z from +X, pitch up from the XY plane. */
    void viewFrom(float yaw, float pitch);
    /**
     * Where the camera is, to come back to: the point it looks at (x, y, z),
     * yaw, pitch, and how far back it is in mm. Where it's going, if it's moving.
     */
    std::array<float, 6> view() const;
    /** Moves smoothly to a view as view() gives it. */
    void setView(const std::array<float, 6>& v);

    /** The view-projection matrix of the last frame drawn, column-major, for mapping touches. */
    const float* viewProjection() const { return lastViewProjection_; }
    int width() const { return width_; }
    int height() const { return height_; }

    /** The camera's turn, for the orientation cube: yaw and pitch in radians. */
    float yaw() const { return yaw_; }
    float pitch() const { return pitch_; }

private:
    struct Gpu {
        uint32_t faceVao = 0, faceVbo = 0, faceIbo = 0;
        uint32_t edgeVao = 0, edgeVbo = 0, edgeIbo = 0;
        uint32_t faceSelected = 0, edgeSelected = 0;  // R8 textures, one texel per face or edge.
        int faceIndices = 0, edgeIndices = 0;
        float edgeColour[4];
        float faceColour[4];
        int finish = 0;
        float centre[3] = {};
        bool behind = false;
        bool body = false;
        uint32_t faceCount = 0, edgeCount = 0;
        uint32_t cornerVao = 0, cornerVbo = 0;
        int cornerCount = 0;
    };

    void upload();
    void uploadSelection();
    void uploadSculpt();
    void drawSculpt(const float* vp, const float* normal);
    /** Writes [count] triangles' sides as lines from [from], into the bound line element buffer. */
    void uploadLines(size_t from, size_t count);
    void releaseGpu();
    void camera(float* viewProjection, float* normal, bool centred = false) const;
    void drawScene(bool ids, const float* vp, const float* normal);
    void ensurePickTarget();
    /** Draws face and edge ids into the pick buffer, which is left bound. */
    void drawIds();
    /** Millimetres per screen pixel at the target's distance. */
    float perPixel() const;
    /** How far back the camera is to fit the model in the uncovered part of the view. */
    float distance() const;
    /** Moves the covered edges a step towards their goal. True while they're still moving. */
    bool easeCovered();
    static Pick fromId(uint32_t v);
    void animate();

    // GL objects.
    uint32_t faceProgram_ = 0, edgeProgram_ = 0, faceIdProgram_ = 0, edgeIdProgram_ = 0;
    uint32_t cornerProgram_ = 0, cornerIdProgram_ = 0, canvasProgram_ = 0;
    std::vector<Canvas> canvases_;
    std::vector<uint32_t> canvasTextures_;
    uint32_t canvasVao_ = 0, canvasVbo_ = 0;
    bool canvasesDirty_ = false;
    void drawCanvases(const float* vp);
    uint32_t pickFbo_ = 0, pickColour_ = 0, pickDepth_ = 0;
    int pickWidth_ = 0, pickHeight_ = 0;
    std::vector<Gpu> gpu_;

    int light_ = 0, background_ = 0;
    bool outlines_ = true;
    int width_ = 1, height_ = 1;
    float lastViewProjection_[16] = {};
    float clip_[4] = {0, 0, 1, 0};
    bool clipping_ = false;
    int analysis_ = 0;
    bool areasFirst_ = false;
    // The mesh being sculpted, and its GPU copies with room to grow.
    Sculpt* sculpt_ = nullptr;
    uint32_t sculptVao_ = 0, sculptVbo_ = 0, sculptIbo_ = 0, blankTexture_ = 0;
    uint32_t sculptLineVao_ = 0, sculptLineIbo_ = 0, lineProgram_ = 0;
    int sculptLook_ = 0;
    bool sculptWire_ = false;
    size_t sculptVertexRoom_ = 0, sculptTriangleRoom_ = 0;
    void frame(const float lo[3], const float hi[3], bool refit);
    float covered_[4] = {0, 0, 0, 0};      // Left, top, right, bottom, pixels, as drawn now.
    float coveredGoal_[4] = {0, 0, 0, 0};  // Where they're heading.
    float limit_ = 0;
    float pull_[3] = {0, 0, 1};
    float bedZ_ = 0;  // The lowest point of the bodies, where the bed is.
    float density_ = 1;

    std::vector<DisplayMesh> bodies_;
    bool bodiesDirty_ = false;
    std::vector<Pick> selection_;
    bool selectionDirty_ = false;
    Pick hover_;

    // Camera. Z is up, as on a print bed; the camera orbits target_.
    float centre_[3] = {0, 0, 0};
    float boxLo_[3] = {0, 0, 0}, boxHi_[3] = {0, 0, 0};  // The box round what was shown last.
    bool hasBox_ = false;
    // An empty design is framed for a part about 80 mm across, a usual size for a print.
    float radius_ = 40;
    float reach_ = 0;  // From centre_ to the farthest thing shown, planes, axes and pictures too, for the clipping planes.
    void updateReach();
    float target_[3] = {0, 0, 0};
    float yaw_ = -0.9f, pitch_ = 0.45f;
    float zoom_ = 1;  // 1 frames the whole model; larger is closer.

    // A smooth move: from the camera as it was to a goal, over kMoveSeconds.
    struct View {
        float target[3], yaw, pitch, zoom;
    };
    bool moving_ = false;
    View from_{}, to_{};
    std::chrono::steady_clock::time_point moveStart_;
};

}  // namespace pm
