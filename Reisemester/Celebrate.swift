import SwiftUI

struct Toast: Identifiable, Equatable {
    let id = UUID()
    let text: String
}

/// Friendly fox mascot that bobs up and down.
struct MascotView: View {
    var size: CGFloat = 72
    @State private var bob = false
    var body: some View {
        Text("🦊").font(.system(size: size * 0.62))
            .frame(width: size, height: size)
            .background(Circle().fill(.white))
            .overlay(Circle().strokeBorder(Theme.fixedInk, lineWidth: 2))
            .offset(y: bob ? -4 : 4)
            .onAppear { withAnimation(.easeInOut(duration: 1.1).repeatForever(autoreverses: true)) { bob = true } }
    }
}

struct ConfettiOverlay: View {
    let token: Int
    @State private var pieces: [Piece] = []
    @State private var go = false

    struct Piece: Identifiable {
        let id = UUID()
        let x: CGFloat, size: CGFloat, drift: CGFloat
        let color: Color
        let delay: Double, dur: Double, spin: Double
    }

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .topLeading) {
                ForEach(pieces) { p in
                    RoundedRectangle(cornerRadius: 2).fill(p.color)
                        .frame(width: p.size, height: p.size * 1.6)
                        .rotationEffect(.degrees(go ? p.spin : 0))
                        .offset(x: p.x * geo.size.width + (go ? p.drift : 0), y: go ? geo.size.height + 40 : -40)
                        .opacity(go ? 0 : 1)
                        .animation(.easeIn(duration: p.dur).delay(p.delay), value: go)
                }
            }
        }
        .allowsHitTesting(false)
        .ignoresSafeArea()
        .onChange(of: token) { _, _ in fire() }
    }

    private func fire() {
        let colors: [Color] = [Theme.sign, Theme.coral, Theme.sky, Theme.mint, Theme.grape, .white]
        var t = Transaction(); t.disablesAnimations = true
        withTransaction(t) {
            go = false
            pieces = (0..<46).map { _ in
                Piece(x: .random(in: 0...1), size: .random(in: 6...11), drift: .random(in: -60...60),
                      color: colors.randomElement() ?? Theme.sign, delay: .random(in: 0...0.5),
                      dur: .random(in: 1.4...2.4), spin: .random(in: -540...540))
            }
        }
        Task {
            try? await Task.sleep(for: .milliseconds(40))
            go = true
            try? await Task.sleep(for: .seconds(3.2))
            pieces = []
        }
    }
}

struct ToastOverlay: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        VStack {
            if let t = store.toast {
                Text(t.text)
                    .font(.headline.weight(.heavy)).foregroundStyle(Theme.fixedInk)
                    .padding(.horizontal, 18).padding(.vertical, 10)
                    .background(Theme.sign, in: Capsule())
                    .overlay(Capsule().strokeBorder(Theme.fixedInk, lineWidth: 2))
                    .transition(.move(edge: .top).combined(with: .opacity))
                    .task(id: t.id) {
                        try? await Task.sleep(for: .seconds(1.8))
                        if store.toast?.id == t.id { withAnimation { store.toast = nil } }
                    }
            }
            Spacer()
        }
        .padding(.top, 6)
        .animation(.spring(duration: 0.4), value: store.toast)
        .allowsHitTesting(false)
    }
}
