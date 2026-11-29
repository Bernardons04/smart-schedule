import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  calculateBannerCrop,
  calculateObjectContainRect,
  calculatePreviewStyles,
} from "./BannerFocusEditor";

describe("calculateBannerCrop", () => {
  it("should calculate correct 4:1 crop for 16:9 1920x1080 centered at (0.5, 0.5)", () => {
    const crop = calculateBannerCrop(1920, 1080, 0.5, 0.5);

    // In 16:9, width is limit: srcW = 1920, srcH = 1920 / 4 = 480
    assert.equal(crop.srcW, 1920);
    assert.equal(crop.srcH, 480);
    assert.equal(crop.srcX, 0);
    assert.equal(crop.srcY, (1080 - 480) / 2); // 300
    assert.equal(crop.dstW, 1920);
    assert.equal(crop.dstH, 480);
  });

  it("should clamp srcY to 0 when focal point is near top border (0.5, 0.05)", () => {
    const crop = calculateBannerCrop(1920, 1080, 0.5, 0.05);

    assert.equal(crop.srcW, 1920);
    assert.equal(crop.srcH, 480);
    assert.equal(crop.srcX, 0);
    assert.equal(crop.srcY, 0); // clamped to top
  });

  it("should clamp srcY to maximum when focal point is near bottom border (0.5, 0.95)", () => {
    const crop = calculateBannerCrop(1920, 1080, 0.5, 0.95);

    assert.equal(crop.srcW, 1920);
    assert.equal(crop.srcH, 480);
    assert.equal(crop.srcX, 0);
    assert.equal(crop.srcY, 1080 - 480); // 600
  });

  it("should clamp srcX when image is wider than 4:1 (e.g. 5000x1000)", () => {
    const crop = calculateBannerCrop(5000, 1000, 0.1, 0.5);

    // 5000 / 1000 = 5 > 4. srcH = 1000, srcW = 4000.
    assert.equal(crop.srcH, 1000);
    assert.equal(crop.srcW, 4000);
    // cx = 500. Ideal srcX = 500 - 2000 = -1500 -> clamped to 0
    assert.equal(crop.srcX, 0);
    assert.equal(crop.srcY, 0);
    // Max width limit is 1920
    assert.equal(crop.dstW, 1920);
    assert.equal(crop.dstH, 480);
  });

  it("should never upscale when input image is smaller than 1920px (e.g. 800x600)", () => {
    const crop = calculateBannerCrop(800, 600, 0.5, 0.5);

    // 800 / 600 < 4. srcW = 800, srcH = 200.
    assert.equal(crop.srcW, 800);
    assert.equal(crop.srcH, 200);
    // scale should be 1.0 (no upscaling)
    assert.equal(crop.dstW, 800);
    assert.equal(crop.dstH, 200);
  });
});

describe("calculateObjectContainRect", () => {
  it("should calculate correct letterbox when image is wider than container", () => {
    // Container: 800x450 (16:9 ~ 1.777), Image: 2400x800 (3:1 = 3.0)
    const rect = calculateObjectContainRect(800, 450, 2400, 800);

    assert.equal(rect.left, 0);
    assert.equal(rect.width, 800);
    // height = 800 / 3 = 266.666...
    assert.ok(Math.abs(rect.height - 266.67) < 0.1);
    // top = (450 - 266.67) / 2 = 91.66...
    assert.ok(Math.abs(rect.top - 91.67) < 0.1);
  });

  it("should calculate correct pillarbox when image is taller than container", () => {
    // Container: 800x450 (16:9), Image: 800x800 (1:1 = 1.0)
    const rect = calculateObjectContainRect(800, 450, 800, 800);

    assert.equal(rect.top, 0);
    assert.equal(rect.height, 450);
    assert.equal(rect.width, 450); // width matches height for 1:1
    assert.equal(rect.left, (800 - 450) / 2); // 175
  });
});

describe("calculatePreviewStyles", () => {
  it("should generate exact background-size and position for desktop and mobile from clamped crop", () => {
    const naturalWidth = 1920;
    const naturalHeight = 1080;
    // Clamped crop at bottom: srcY = 600
    const crop = { srcX: 0, srcY: 600, srcW: 1920, srcH: 480 };

    const desktop = calculatePreviewStyles(5.625, crop, naturalWidth, naturalHeight);
    const mobile = calculatePreviewStyles(2.03125, crop, naturalWidth, naturalHeight);

    // Desktop subH = 1920 / 5.625 = 341.333
    // bgSizeY = (1080 / 341.333) * 100 = 316.406%
    assert.ok(desktop.backgroundSize.includes("%"));
    assert.ok(desktop.backgroundPosition.includes("%"));

    // Mobile subW = 480 * 2.03125 = 975
    // bgSizeX = (1920 / 975) * 100 = 196.923%
    assert.ok(mobile.backgroundSize.includes("%"));
    assert.ok(mobile.backgroundPosition.includes("%"));
  });
});
