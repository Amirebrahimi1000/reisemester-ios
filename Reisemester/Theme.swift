import SwiftUI
import UIKit

extension Color {
    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { trait in
            let hex = trait.userInterfaceStyle == .dark ? dark : light
            return UIColor(
                red: CGFloat((hex >> 16) & 0xFF) / 255,
                green: CGFloat((hex >> 8) & 0xFF) / 255,
                blue: CGFloat(hex & 0xFF) / 255,
                alpha: 1
            )
        })
    }
}

enum Theme {
    static let canvas = Color(light: 0xF4EBD9, dark: 0x131D28)
    static let surface = Color(light: 0xFFFFFF, dark: 0x1E2B3A)
    static let ink = Color(light: 0x1D2B3A, dark: 0xF3EBDA)
    static let muted = Color(light: 0x6B7785, dark: 0x9AA8B8)
    static let sign = Color(light: 0xF2B705, dark: 0xF2B705)
    static let alpine = Color(light: 0x1F4E79, dark: 0x4C8FCB)
    static let alpineDeep = Color(light: 0x1F4E79, dark: 0x1F4E79)
    static let good = Color(light: 0x2E9E5B, dark: 0x3DBB70)
    static let bad = Color(light: 0xD1493F, dark: 0xE8645A)
    static let outline = Color(light: 0x1D2B3A, dark: 0x3A4C60)
    static let coral = Color(light: 0xFF6B57, dark: 0xFF7A68)
    static let sky = Color(light: 0x35B6E8, dark: 0x4CC3F0)
    static let mint = Color(light: 0x2FBF8F, dark: 0x3CCB9B)
    static let grape = Color(light: 0x8F6BF0, dark: 0xA283F5)
    static let fixedInk = Color(red: 0.114, green: 0.169, blue: 0.227)
    static let palette: [Color] = [coral, sky, mint, grape, sign, alpineDeep]
    static let radius: CGFloat = 20
}

/// Chunky enamel-sign card: white surface with a navy outline.
struct SignCard: ViewModifier {
    var fill: Color = Theme.surface
    func body(content: Content) -> some View {
        content
            .background(fill, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: Theme.radius, style: .continuous)
                    .strokeBorder(Theme.outline, lineWidth: 2)
            )
    }
}

extension View {
    func signCard(fill: Color = Theme.surface) -> some View { modifier(SignCard(fill: fill)) }
}

struct SignButtonStyle: ButtonStyle {
    var tint: Color = Theme.alpineDeep
    var foreground: Color = .white
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline.weight(.bold))
            .foregroundStyle(foreground)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 16)
            .background(tint, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: Theme.radius, style: .continuous)
                    .strokeBorder(Theme.outline, lineWidth: 2)
            )
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.spring(duration: 0.2), value: configuration.isPressed)
    }
}

struct StarBadge: View {
    let count: Int
    var body: some View {
        HStack(spacing: 4) {
            Image(systemName: "star.fill").foregroundStyle(Theme.sign)
            Text("\(count)").contentTransition(.numericText()).fontWeight(.heavy)
        }
        .font(.subheadline)
        .foregroundStyle(Theme.ink)
        .padding(.horizontal, 12).padding(.vertical, 6)
        .background(Theme.surface, in: Capsule())
        .overlay(Capsule().strokeBorder(Theme.outline, lineWidth: 2))
        .animation(.snappy, value: count)
    }
}

struct ScreenBackground: ViewModifier {
    func body(content: Content) -> some View {
        content
            .scrollContentBackground(.hidden)
            .background(Theme.canvas.ignoresSafeArea())
    }
}
extension View { func screenBackground() -> some View { modifier(ScreenBackground()) } }
