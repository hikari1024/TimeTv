// TimeTv icon generator — macOS CoreGraphics / CoreText
// Reproducible: swift design/TimeTvIcon.swift
// Outputs launcher mipmaps, TV banner and a design preview board.
import AppKit
import CoreGraphics
import CoreText
import Foundation

// MARK: - Palette (matches res/values/colors.xml)
let BG       = CGColor(red: 0.043, green: 0.051, blue: 0.071, alpha: 1)   // #0B0D12
let BG_TOP   = CGColor(red: 0.102, green: 0.133, blue: 0.200, alpha: 1)   // #1A2233
let INK      = CGColor(red: 0.961, green: 0.969, blue: 0.980, alpha: 1)   // #F5F7FA
let MUTED    = CGColor(red: 0.431, green: 0.467, blue: 0.545, alpha: 1)   // #6E778B
let RED      = CGColor(red: 1.000, green: 0.231, blue: 0.275, alpha: 1)   // #FF3B46
let ACCENT   = CGColor(red: 0.898, green: 0.035, blue: 0.078, alpha: 1)   // #E50914

let ROOT = URL(fileURLWithPath: CommandLine.arguments.count > 1
    ? CommandLine.arguments[1]
    : NSString(string: "~/WorkBuddy/2026-12-28-14-20-05/Koreplay-TV/android-tv").expandingTildeInPath)
let RES = ROOT.appendingPathComponent("app/src/main/res")
let DESIGN = ROOT.appendingPathComponent("design")

func hex(_ c: CGColor) -> String {
    let x = c.components!
    return String(format: "#%02X%02X%02X", Int(round(x[0]*255)), Int(round(x[1]*255)), Int(round(x[2]*255)))
}

// MARK: - Canvas (CoreGraphics y-up origin at bottom-left; Y() converts "distance from top")
func canvas(_ w: CGFloat, _ h: CGFloat, _ body: (CGContext, CGFloat, CGFloat) -> Void) -> CGImage {
    let ctx = CGContext(data: nil, width: Int(w), height: Int(h), bitsPerComponent: 8,
                        bytesPerRow: 0, space: CGColorSpaceCreateDeviceRGB(),
                        bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
    ctx.interpolationQuality = .high
    ctx.setAllowsAntialiasing(true)
    body(ctx, w, h)
    return ctx.makeImage()!
}

func Y(_ h: CGFloat, _ fromTop: CGFloat) -> CGFloat { h - fromTop }

func writePNG(_ image: CGImage, to url: URL) throws {
    try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
    let rep = NSBitmapImageRep(cgImage: image)
    try rep.representation(using: .png, properties: [:])!.write(to: url)
}

// MARK: - Geometry
// Superellipse (squircle) — the modern rounded-square silhouette used by current icon systems.
func squircle(cx: CGFloat, cy: CGFloat, a: CGFloat, n: CGFloat = 4.6) -> CGPath {
    let p = CGMutablePath()
    let steps = 360
    for i in 0...steps {
        let t = CGFloat.pi * 2 * CGFloat(i) / CGFloat(steps)
        let c = cos(t), s = sin(t)
        let x = cx + a * pow(abs(c), 2/n) * (c >= 0 ? 1 : -1)
        let y = cy + a * pow(abs(s), 2/n) * (s >= 0 ? 1 : -1)
        if i == 0 { p.move(to: CGPoint(x: x, y: y)) } else { p.addLine(to: CGPoint(x: x, y: y)) }
    }
    p.closeSubpath()
    return p
}

// Clock angle: 0 = 12 o'clock, clockwise, in y-up coordinates.
func dir(_ deg: CGFloat) -> CGPoint {
    let r = deg * CGFloat.pi / 180
    return CGPoint(x: sin(r), y: cos(r))
}

func arcPoints(c: CGPoint, r: CGFloat, from: CGFloat, to: CGFloat) -> CGPath {
    let p = CGMutablePath()
    let steps = max(8, Int(abs(to - from) / 2))
    for i in 0...steps {
        let a = from + (to - from) * CGFloat(i) / CGFloat(steps)
        let d = dir(a)
        let pt = CGPoint(x: c.x + d.x * r, y: c.y + d.y * r)
        if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
    }
    return p
}

func stroke(_ ctx: CGContext, _ path: CGPath, _ color: CGColor, _ width: CGFloat) {
    ctx.addPath(path)
    ctx.setStrokeColor(color)
    ctx.setLineWidth(width)
    ctx.setLineCap(.round)
    ctx.setLineJoin(.round)
    ctx.strokePath()
}

func line(_ ctx: CGContext, from: CGPoint, to: CGPoint, _ color: CGColor, _ width: CGFloat) {
    let p = CGMutablePath(); p.move(to: from); p.addLine(to: to)
    stroke(ctx, p, color, width)
}

func dot(_ ctx: CGContext, c: CGPoint, r: CGFloat, _ color: CGColor) {
    ctx.addArc(center: c, radius: r, startAngle: 0, endAngle: .pi * 2, clockwise: true)
    ctx.setFillColor(color); ctx.fillPath()
}

func gradient(_ ctx: CGContext, from: CGPoint, to: CGPoint, _ colors: [CGColor], _ locs: [CGFloat] = [0, 1]) {
    let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors as CFArray, locations: locs)!
    ctx.drawLinearGradient(g, start: from, end: to, options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
}

// MARK: - Core element: the clock mark
// Deliberately abstract: no numerals, no tick marks, two rounded hands at the classic 10:10
// position (symmetric upward "V"), one brand-red accent arc at 12 o'clock.
func clock(_ ctx: CGContext, c: CGPoint, s: CGFloat) {
    let ringR = s * 0.300
    let ringW = s * 0.050

    // Outer ring
    stroke(ctx, arcPoints(c: c, r: ringR, from: 0, to: 360), INK, ringW)
    // Red progress arc across 12 o'clock — the single accent
    stroke(ctx, arcPoints(c: c, r: ringR, from: -15, to: 15), RED, ringW)

    // Hands: 10:10
    let hourEnd = CGPoint(x: c.x + dir(305).x * s * 0.158, y: c.y + dir(305).y * s * 0.158)
    let minEnd  = CGPoint(x: c.x + dir(60).x  * s * 0.232, y: c.y + dir(60).y  * s * 0.232)
    line(ctx, from: c, to: hourEnd, INK, s * 0.058)
    line(ctx, from: c, to: minEnd,  RED, s * 0.048)
    dot(ctx, c: c, r: s * 0.027, INK)
}

// MARK: - Launcher icon
func launcher(_ size: CGFloat) -> CGImage {
    canvas(size, size) { ctx, w, h in
        let c = CGPoint(x: w/2, y: h/2)
        let shape = squircle(cx: c.x, cy: c.y, a: w/2, n: 4.6)
        ctx.saveGState()
        ctx.addPath(shape); ctx.clip()
        gradient(ctx, from: CGPoint(x: 0, y: h), to: CGPoint(x: w, y: 0), [BG_TOP, BG])
        // soft top-left lift
        let glow = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(),
                              colors: [CGColor(red: 1, green: 1, blue: 1, alpha: 0.075),
                                       CGColor(red: 1, green: 1, blue: 1, alpha: 0)] as CFArray,
                              locations: [0, 1])!
        ctx.drawRadialGradient(glow, startCenter: CGPoint(x: w*0.22, y: h*0.82), startRadius: 0,
                               endCenter: CGPoint(x: w*0.22, y: h*0.82), endRadius: w*0.72, options: [])
        ctx.restoreGState()
        // hairline inner edge for definition on dark TV launchers
        stroke(ctx, squircle(cx: c.x, cy: c.y, a: w/2 - max(0.6, w/1024), n: 4.6),
               CGColor(red: 1, green: 1, blue: 1, alpha: 0.10), max(0.6, w/512))
        clock(ctx, c: c, s: w)
    }
}

// MARK: - Text
func text(_ str: String, in ctx: CGContext, x: CGFloat, baselineFromTop: CGFloat,
          size: CGFloat, color: CGColor, tracking: CGFloat = 0, bold: Bool = true) -> CGFloat {
    let nsFont = bold ? NSFont.boldSystemFont(ofSize: size) : NSFont.systemFont(ofSize: size)
    let font = CTFontCreateWithName(nsFont.fontName as CFString, size, nil)
    var attrs: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: color]
    if tracking != 0 { attrs[.kern] = tracking }
    let line = CTLineCreateWithAttributedString(NSAttributedString(string: str, attributes: attrs))
    ctx.textPosition = CGPoint(x: x, y: Y(CGFloat(ctx.height), baselineFromTop))
    CTLineDraw(line, ctx)
    return CGFloat(CTLineGetTypographicBounds(line, nil, nil, nil))
}

// MARK: - TV banner (320x180, Android TV requirement)
func banner() -> CGImage {
    let w: CGFloat = 320, h: CGFloat = 180
    return canvas(w, h) { ctx, w, h in
        gradient(ctx, from: CGPoint(x: 0, y: h), to: CGPoint(x: w, y: 0), [BG_TOP, BG])
        let glow = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(),
                              colors: [CGColor(red: 0.898, green: 0.035, blue: 0.078, alpha: 0.16),
                                       CGColor(red: 0.898, green: 0.035, blue: 0.078, alpha: 0)] as CFArray,
                              locations: [0, 1])!
        ctx.drawRadialGradient(glow, startCenter: CGPoint(x: w*0.86, y: h*0.5), startRadius: 0,
                               endCenter: CGPoint(x: w*0.86, y: h*0.5), endRadius: w*0.55, options: [])

        // icon block on the left
        let s: CGFloat = 116
        let ox: CGFloat = 22, oyTop: CGFloat = 32
        ctx.saveGState()
        ctx.translateBy(x: ox, y: Y(h, oyTop + s))
        let sub = launcher(s)
        ctx.draw(sub, in: CGRect(x: 0, y: 0, width: s, height: s))
        ctx.restoreGState()

        _ = text("TimeTv", in: ctx, x: 158, baselineFromTop: 92, size: 39, color: INK, tracking: -1.2)
        _ = text("ANDROID TV", in: ctx, x: 160, baselineFromTop: 116, size: 10, color: MUTED, tracking: 2.2)
        // accent rule
        line(ctx, from: CGPoint(x: 160, y: Y(h, 128)), to: CGPoint(x: 190, y: Y(h, 128)), RED, 2)
    }
}

// MARK: - Design preview board
func preview() -> CGImage {
    let w: CGFloat = 1200, h: CGFloat = 720
    return canvas(w, h) { ctx, w, h in
        gradient(ctx, from: CGPoint(x: 0, y: h), to: CGPoint(x: w, y: 0), [BG_TOP, BG])
        let glow = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(),
                              colors: [CGColor(red: 1, green: 1, blue: 1, alpha: 0.035),
                                       CGColor(red: 1, green: 1, blue: 1, alpha: 0)] as CFArray,
                              locations: [0, 1])!
        ctx.drawRadialGradient(glow, startCenter: CGPoint(x: w*0.1, y: h*0.9), startRadius: 0,
                               endCenter: CGPoint(x: w*0.1, y: h*0.9), endRadius: w*0.8, options: [])

        _ = text("TimeTv", in: ctx, x: 64, baselineFromTop: 74, size: 30, color: INK, tracking: -0.6)
        _ = text("ICON SYSTEM  /  0.0.1", in: ctx, x: 65, baselineFromTop: 98, size: 11, color: MUTED, tracking: 2.0)

        // hero icon
        let hero: CGFloat = 320
        ctx.draw(launcher(hero), in: CGRect(x: 64, y: Y(h, 148 + hero), width: hero, height: hero))
        _ = text("01  /  PRIMARY", in: ctx, x: 64, baselineFromTop: 496, size: 12, color: MUTED, tracking: 1.4)

        // scalability samples
        _ = text("02  /  SCALABILITY", in: ctx, x: 468, baselineFromTop: 172, size: 12, color: MUTED, tracking: 1.4)
        let sizes: [(CGFloat, String)] = [(96, "96 px"), (72, "72 px"), (48, "48 px")]
        var x: CGFloat = 468
        for (s, label) in sizes {
            ctx.draw(launcher(s), in: CGRect(x: x, y: Y(h, 220 + s), width: s, height: s))
            _ = text(label, in: ctx, x: x, baselineFromTop: 348, size: 11, color: MUTED, tracking: 0.6)
            x += 128
        }

        // banner
        _ = text("03  /  TV BANNER  320 x 180", in: ctx, x: 468, baselineFromTop: 404, size: 12, color: MUTED, tracking: 1.4)
        ctx.draw(banner(), in: CGRect(x: 468, y: Y(h, 428 + 180), width: 320, height: 180))

        // palette
        _ = text("04  /  PALETTE", in: ctx, x: 860, baselineFromTop: 404, size: 12, color: MUTED, tracking: 1.4)
        let swatches: [(CGColor, String)] = [(INK, "INK " + hex(INK)), (RED, "RED " + hex(RED)),
                                             (ACCENT, "ACC " + hex(ACCENT)), (BG_TOP, "BG  " + hex(BG_TOP))]
        var sy: CGFloat = 440
        for (c, label) in swatches {
            ctx.setFillColor(c)
            ctx.fill(CGRect(x: 860, y: Y(h, sy), width: 22, height: 22))
            _ = text(label, in: ctx, x: 894, baselineFromTop: sy + 16.5, size: 11, color: MUTED, tracking: 0.4)
            sy += 36
        }
        line(ctx, from: CGPoint(x: 64, y: Y(h, 640)), to: CGPoint(x: 1136, y: Y(h, 640)),
             CGColor(red: 1, green: 1, blue: 1, alpha: 0.10), 1)
        _ = text("SQUIRCLE  n=4.6    10:10 HANDS    NO TICKS    SINGLE RED ACCENT ARC",
                 in: ctx, x: 64, baselineFromTop: 674, size: 11, color: MUTED, tracking: 1.2)
        _ = text("Generated with CoreGraphics  /  design/TimeTvIcon.swift",
                 in: ctx, x: 64, baselineFromTop: 700, size: 11, color: MUTED, tracking: 0.6)
    }
}

// MARK: - Emit
let sizes: [(String, CGFloat)] = [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]
for (name, s) in sizes {
    try writePNG(launcher(s), to: RES.appendingPathComponent("mipmap-\(name)/ic_launcher.png"))
    print("mipmap-\(name)/ic_launcher.png  \(Int(s))x\(Int(s))")
}
try writePNG(banner(), to: RES.appendingPathComponent("drawable/tv_banner.png"))
print("drawable/tv_banner.png  320x180")
try writePNG(launcher(512), to: DESIGN.appendingPathComponent("icon-512.png"))
try writePNG(preview(), to: DESIGN.appendingPathComponent("icon-preview.png"))
print("design/icon-512.png, design/icon-preview.png")
