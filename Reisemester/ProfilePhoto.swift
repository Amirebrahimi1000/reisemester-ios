import SwiftUI
import PhotosUI
import UIKit
import ImageIO
import UniformTypeIdentifiers

/// Real profile photos (spec 0b). Every player always has an emoji; the photo is optional,
/// stays on this phone and is never put in the QR code.
nonisolated enum ProfilePhoto {
    static let side = 512
    static let quality = 0.8

    /// The app's own `profiles/` folder in Documents.
    static var defaultDirectory: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("profiles", isDirectory: true)
    }

    /// A new, never reused file name, so a file that is on screen is never overwritten.
    static func newFileName(for memberId: String) -> String {
        let safe = String(memberId.unicodeScalars.filter { CharacterSet.alphanumerics.contains($0) || $0 == "-" }.prefix(64))
        return "\(safe.isEmpty ? "player" : safe)-\(UUID().uuidString).jpg"
    }

    /// Only a plain file name inside the profiles folder is accepted (no paths).
    static func isSafeFileName(_ name: String) -> Bool {
        !name.isEmpty && !name.contains("/") && !name.hasPrefix(".") && (name as NSString).lastPathComponent == name
    }

    /// Centre square crop, scaled to 512 × 512, JPEG quality 0.8. Respects the photo's orientation.
    /// Returns nil if the bytes are not an image. Safe to call off the main thread.
    static func normalized(_ data: Data) -> Data? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil), CGImageSourceGetCount(source) > 0,
              let props = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
              let pw = props[kCGImagePropertyPixelWidth] as? Int, let ph = props[kCGImagePropertyPixelHeight] as? Int,
              pw > 0, ph > 0 else { return nil }
        // Downsample while decoding (cheap on memory), keeping the short side at least 512 px.
        let long = Double(max(pw, ph)), short = Double(min(pw, ph))
        let maxPixel = max(side, Int((Double(side) * long / short).rounded(.up)))
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixel,
        ]
        guard let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else { return nil }
        let w = Double(image.width), h = Double(image.height)
        guard w > 0, h > 0,
              let ctx = CGContext(data: nil, width: side, height: side, bitsPerComponent: 8, bytesPerRow: 0,
                                  space: CGColorSpace(name: CGColorSpace.sRGB)!,
                                  bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue) else { return nil }
        ctx.interpolationQuality = .high
        let scale = Double(side) / min(w, h)
        let dw = w * scale, dh = h * scale
        ctx.draw(image, in: CGRect(x: (Double(side) - dw) / 2, y: (Double(side) - dh) / 2, width: dw, height: dh))
        guard let square = ctx.makeImage() else { return nil }
        let out = NSMutableData()
        guard let dest = CGImageDestinationCreateWithData(out, UTType.jpeg.identifier as CFString, 1, nil) else { return nil }
        CGImageDestinationAddImage(dest, square, [kCGImageDestinationLossyCompressionQuality: quality] as CFDictionary)
        guard CGImageDestinationFinalize(dest) else { return nil }
        return out as Data
    }

    /// `normalized` on a background thread, so big camera photos never stall the UI.
    static func normalizedInBackground(_ data: Data) async -> Data? {
        await Task.detached(priority: .userInitiated) { normalized(data) }.value
    }
    static func normalizedInBackground(_ image: UIImage) async -> Data? {
        await Task.detached(priority: .userInitiated) { image.jpegData(compressionQuality: 0.95).flatMap(normalized) }.value
    }

    /// Decoded photos by file URL. File names are never reused, so an entry can never be stale.
    private static let cache = NSCache<NSURL, UIImage>()
    static func image(at url: URL) -> UIImage? {
        if let hit = cache.object(forKey: url as NSURL) { return hit }
        guard let img = UIImage(contentsOfFile: url.path) else { return nil }
        cache.setObject(img, forKey: url as NSURL)
        return img
    }
}

extension GameStore {
    /// The stored photo of a player on this phone, or nil (always nil for remote players).
    func photoURL(for member: FamilyMember) -> URL? {
        guard let name = member.photo, ProfilePhoto.isSafeFileName(name) else { return nil }
        return profilesDir.appendingPathComponent(name)
    }

    /// Saves a new profile photo for a player. The new file is written completely first, then
    /// the player is updated, then the old file is deleted. Returns false and changes nothing
    /// if the player doesn't exist, the bytes aren't an image or the file can't be written.
    @discardableResult
    func setMemberPhoto(memberId: String, data: Data) -> Bool {
        guard members.contains(where: { $0.id == memberId }), let jpeg = ProfilePhoto.normalized(data) else { return false }
        let name = ProfilePhoto.newFileName(for: memberId)
        let url = profilesDir.appendingPathComponent(name)
        do {
            try FileManager.default.createDirectory(at: profilesDir, withIntermediateDirectories: true)
            try jpeg.write(to: url, options: .atomic)
        } catch { return false }
        // Re-check after the write (all on the main actor, so nothing can have changed, but be explicit).
        guard let i = members.firstIndex(where: { $0.id == memberId }) else {
            try? FileManager.default.removeItem(at: url)
            return false
        }
        let old = members[i].photo
        members[i].photo = name
        if let old, old != name { removeProfileFile(old) }
        return true
    }

    /// Back to the emoji: clears the field first, then deletes the file.
    func removeMemberPhoto(memberId: String) {
        guard let i = members.firstIndex(where: { $0.id == memberId }), let old = members[i].photo else { return }
        members[i].photo = nil
        removeProfileFile(old)
    }

    func removeProfileFile(_ name: String) {
        guard ProfilePhoto.isSafeFileName(name) else { return }
        try? FileManager.default.removeItem(at: profilesDir.appendingPathComponent(name))
    }
}

// MARK: - Picking a photo

/// "Take photo" / "Choose from photos" / "Remove photo" and the hint, shown under the emoji grid.
/// Only the newest pick is applied: every action bumps `generation`, and a slow load that
/// finishes after the user did something else is ignored.
struct ProfilePhotoPicker: View {
    let hasPhoto: Bool
    var onPicked: (Data) -> Void
    var onRemove: () -> Void

    @State private var item: PhotosPickerItem?
    @State private var generation = 0
    @State private var showCamera = false
    @State private var loading = false
    @State private var failed = false
    private let cameraAvailable = UIImagePickerController.isSourceTypeAvailable(.camera)

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                if cameraAvailable {
                    Button { showCamera = true } label: { Label(t("Ta bilde", "Take photo"), systemImage: "camera.fill") }
                }
                PhotosPicker(selection: $item, matching: .images) {
                    Label(t("Velg fra bilder", "Choose from photos"), systemImage: "photo.on.rectangle")
                }
                if loading { ProgressView() }
            }
            .font(.subheadline.weight(.bold))
            .buttonStyle(.bordered)
            .tint(Theme.alpine)
            if hasPhoto {
                Button(role: .destructive) { remove() } label: { Label(t("Fjern bilde", "Remove photo"), systemImage: "trash") }
                    .font(.subheadline.weight(.bold))
                    .buttonStyle(.bordered)
            }
            if failed {
                Text(t("Klarte ikke å bruke bildet. Prøv et annet.", "Couldn't use that photo. Try another one."))
                    .font(.caption.weight(.semibold)).foregroundStyle(Theme.coral)
            }
            Text(t("Bildet blir bare på denne telefonen. Deler dere poengtavla med QR, vises emojien.", "The photo stays on this phone. If you share the leaderboard by QR, the emoji is shown."))
                .font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
        }
        .onChange(of: item) { _, new in
            guard let new else { return }
            item = nil // so picking the same photo again still counts
            let gen = begin()
            Task {
                let raw = try? await new.loadTransferable(type: Data.self)
                var prepared: Data?
                if let raw { prepared = await ProfilePhoto.normalizedInBackground(raw) }
                finish(gen, prepared)
            }
        }
        .fullScreenCover(isPresented: $showCamera) {
            CameraPicker { image in
                let gen = begin()
                Task { finish(gen, await ProfilePhoto.normalizedInBackground(image)) }
            }
            .ignoresSafeArea()
        }
    }

    private func begin() -> Int {
        generation += 1
        loading = true
        failed = false
        return generation
    }
    /// Runs on the main actor (the view's isolation); stale results are dropped.
    private func finish(_ gen: Int, _ data: Data?) {
        guard gen == generation else { return }
        loading = false
        if let data { onPicked(data) } else { failed = true }
    }
    private func remove() {
        generation += 1 // a pick still loading must not bring the photo back
        loading = false
        failed = false
        onRemove()
    }
}

/// The system camera (UIImagePickerController). Only shown when a camera exists.
struct CameraPicker: UIViewControllerRepresentable {
    var onImage: (UIImage) -> Void
    @Environment(\.dismiss) private var dismiss

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let c = UIImagePickerController()
        c.sourceType = .camera
        c.cameraDevice = UIImagePickerController.isCameraDeviceAvailable(.front) ? .front : .rear
        c.delegate = context.coordinator
        return c
    }
    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}
    func makeCoordinator() -> Coordinator { Coordinator(self) }

    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let parent: CameraPicker
        init(_ parent: CameraPicker) { self.parent = parent }
        func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            if let image = info[.originalImage] as? UIImage { parent.onImage(image) }
            parent.dismiss()
        }
        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) { parent.dismiss() }
    }
}
