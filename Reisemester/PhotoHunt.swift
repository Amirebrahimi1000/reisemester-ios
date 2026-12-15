import SwiftUI
import AVFoundation
import PhotosUI
import UIKit

struct PhotoTask: Identifiable, Hashable {
    let id: String
    let emoji: String
    let title: String
    let modes: [TravelMode]? // nil = every way of travelling
}

enum PhotoData {
    /// Computed so the titles follow the chosen language.
    static var tasks: [PhotoTask] { [
        PhotoTask(id: "ukjent-ord", emoji: "🔤", title: t("Et skilt med et ord du ikke forstår", "A sign with a word you don't understand"), modes: nil),
        PhotoTask(id: "kirke", emoji: "⛪", title: t("En kirke med løktårn", "A church with an onion dome"), modes: nil),
        PhotoTask(id: "rar-bygning", emoji: "🏰", title: t("Den rareste bygningen du ser", "The weirdest building you can see"), modes: nil),
        PhotoTask(id: "skilt", emoji: "🚗", title: t("Et bilskilt fra et annet land", "A number plate from another country"), modes: [.car, .bus]),
        PhotoTask(id: "stasjon", emoji: "🚉", title: t("En togstasjon", "A train station"), modes: [.train, .foot]),
        PhotoTask(id: "tog", emoji: "🚆", title: t("Et tog – gjerne i fart!", "A train – moving, if you can!"), modes: [.train]),
        PhotoTask(id: "fly", emoji: "✈️", title: t("Et fly på himmelen eller bakken", "A plane in the sky or on the ground"), modes: [.plane]),
        PhotoTask(id: "flyplass", emoji: "🛫", title: t("Noe på flyplassen", "Something at the airport"), modes: [.plane]),
        PhotoTask(id: "havn", emoji: "⚓", title: t("En havn og en båt", "A harbour and a boat"), modes: [.boat]),
        PhotoTask(id: "bru", emoji: "🌉", title: t("Den lengste brua dere krysser", "The longest bridge you cross"), modes: nil),
        PhotoTask(id: "mat", emoji: "🍽️", title: t("Noe godt dere spiser", "Something yummy you eat"), modes: nil),
        PhotoTask(id: "dyr", emoji: "🐄", title: t("Et dyr som beiter eller går fritt", "An animal grazing or roaming free"), modes: nil),
        PhotoTask(id: "utsikt", emoji: "🏔️", title: t("Utsikten dere stopper for", "A view you stop to look at"), modes: nil),
        PhotoTask(id: "familien", emoji: "🤳", title: t("Hele familien – smil!", "The whole family – smile!"), modes: nil),
        PhotoTask(id: "skilter", emoji: "🪧", title: t("Et morsomt eller rart skilt", "A funny or strange sign"), modes: nil),
    ] }
    static func tasks(for mode: TravelMode) -> [PhotoTask] { tasks.filter { $0.modes == nil || $0.modes!.contains(mode) } }
}

extension GameStore {
    var photoDir: URL {
        let dir = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("photos", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }
    func photoURL(_ p: PhotoEntry) -> URL { photoDir.appendingPathComponent(p.fileName) }
    func photo(for taskId: String) -> PhotoEntry? { progress.photos.first { $0.taskId == taskId } }

    func addPhoto(taskId: String, data: Data, caption: String) {
        let id = UUID().uuidString
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = Lang.isEnglish ? "d MMMM" : "d. MMMM"
        let entry = PhotoEntry(id: id, taskId: taskId, caption: caption, date: f.string(from: now()), memberId: activeMemberId)
        // Write the new file first, so a failed write never loses the old photo.
        do { try data.write(to: photoDir.appendingPathComponent(entry.fileName)) } catch { return }
        let old = photo(for: taskId)
        // One change, so replacing a photo neither adds nor moves stars.
        progress.photos = [entry] + progress.photos.filter { $0.taskId != taskId }
        if let old { try? FileManager.default.removeItem(at: photoURL(old)) }
    }
    func deletePhoto(_ p: PhotoEntry) {
        try? FileManager.default.removeItem(at: photoURL(p))
        progress.photos.removeAll { $0.id == p.id }
    }
    func completePause(_ id: String) { if !progress.pauses.contains(id) { progress.pauses.append(id) } }
    func resetPause(_ id: String) { progress.pauses.removeAll { $0 == id } }
}

// MARK: - Camera (real AVFoundation pipeline, works with the simulator's webcam)

final class CameraModel: NSObject, AVCapturePhotoCaptureDelegate, ObservableObject {
    @Published var denied = false
    @Published var ready = false
    let session = AVCaptureSession()
    private let photoOutput = AVCapturePhotoOutput()
    var onPhoto: ((Data) -> Void)?

    override init() {
        super.init()
        Task.detached(priority: .userInitiated) { [session, photoOutput, self] in
            let status = AVCaptureDevice.authorizationStatus(for: .video)
            guard status == .authorized || status == .notDetermined else {
                await MainActor.run { self.denied = true }; return
            }
            if status == .notDetermined {
                let granted = await AVCaptureDevice.requestAccess(for: .video)
                guard granted else { await MainActor.run { self.denied = true }; return }
            }
            session.beginConfiguration()
            session.sessionPreset = .photo
            let types: [AVCaptureDevice.DeviceType] = [.builtInWideAngleCamera, .builtInUltraWideCamera, .builtInDualCamera, .external]
            let discovery = AVCaptureDevice.DiscoverySession(deviceTypes: types, mediaType: .video, position: .back)
            let device = discovery.devices.first
                ?? AVCaptureDevice.DiscoverySession(deviceTypes: types, mediaType: .video, position: .unspecified).devices.first
            if let device, let input = try? AVCaptureDeviceInput(device: device),
               session.canAddInput(input), session.canAddOutput(photoOutput) {
                session.addInput(input); session.addOutput(photoOutput)
                session.commitConfiguration()
                Task { @MainActor in self.ready = true }
                session.startRunning()
            } else {
                session.commitConfiguration()
                await MainActor.run { self.denied = true }
            }
        }
    }

    func shoot() { photoOutput.capturePhoto(with: AVCapturePhotoSettings(), delegate: self) }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        guard let data = photo.fileDataRepresentation() else { return }
        Task { @MainActor in self.onPhoto?(data) }
    }
}

struct CameraPreview: UIViewRepresentable {
    let session: AVCaptureSession
    func makeUIView(context: Context) -> UIView {
        let v = UIView()
        let layer = AVCaptureVideoPreviewLayer(session: session)
        layer.videoGravity = .resizeAspectFill
        v.layer.addSublayer(layer)
        return v
    }
    func updateUIView(_ uiView: UIView, context: Context) {
        (uiView.layer.sublayers?.first as? AVCaptureVideoPreviewLayer)?.frame = uiView.bounds
    }
}

struct CameraSheet: View {
    @Environment(\.dismiss) private var dismiss
    let task: PhotoTask
    var onPhoto: (Data) -> Void
    @StateObject private var cam = CameraModel()

    var body: some View {
        NavigationStack {
            ZStack {
                if cam.denied {
                    VStack(spacing: 14) {
                        Image(systemName: "camera.fill").font(.system(size: 48)).foregroundStyle(Theme.muted)
                        Text(t("Kameraet er avslått", "The camera is turned off")).font(.headline)
                        Text(t("Slå på kamera i Innstillinger, eller bruk «Velg fra bilder» i stedet.", "Turn on the camera in Settings, or use “Choose from photos” instead.")).font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
                    }.padding(30)
                } else {
                    CameraPreview(session: cam.session).ignoresSafeArea()
                    VStack {
                        Spacer()
                        Button { cam.shoot() } label: {
                            Circle().fill(.white).frame(width: 72, height: 72)
                                .overlay(Circle().strokeBorder(Theme.fixedInk, lineWidth: 3).padding(4))
                        }
                        .disabled(!cam.ready)
                        .padding(.bottom, 30)
                    }
                }
            }
            .navigationTitle(task.title).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Lukk", "Close")) { dismiss() } } }
            .onAppear { cam.onPhoto = { d in onPhoto(d); dismiss() } }
        }
    }
}

// MARK: - Photo hunt

struct PhotoHuntView: View {
    @Environment(GameStore.self) private var store
    @State private var shooting: PhotoTask?
    @State private var picking: PhotoTask?
    @State private var captioning: CaptionRequest?

    struct CaptionRequest: Identifiable {
        let id = UUID()
        let task: PhotoTask
        let data: Data
    }
    @State private var pickedItem: PhotosPickerItem?
    @State private var showDiary = false

    var body: some View {
        let tasks = PhotoData.tasks(for: store.activeTrip.displayMode)
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text(t("Ta bilder av ting på reisen. Hvert bilde gir 3 ⭐ og havner i fotodagboka. Bildene blir på telefonen.", "Take photos of things on your trip. Each photo gives 3 ⭐ and goes into the photo diary. The photos stay on the phone."))
                    .font(.subheadline).foregroundStyle(Theme.muted)
                let found = tasks.filter { store.photo(for: $0.id) != nil }.count
                HStack {
                    Text(t("\(found) av \(tasks.count) bilder", "\(found) of \(tasks.count) photos")).font(.headline.weight(.heavy))
                    Spacer()
                    if found > 0 { Button(t("Se fotodagboka", "See the photo diary")) { showDiary = true }.font(.subheadline.weight(.bold)) }
                }
                ForEach(tasks) { pt in
                    let p = store.photo(for: pt.id)
                    HStack(alignment: .top, spacing: 12) {
                        if let p, let ui = UIImage(contentsOfFile: store.photoURL(p).path) {
                            Image(uiImage: ui).resizable().scaledToFill().frame(width: 64, height: 64).clipShape(RoundedRectangle(cornerRadius: 12))
                        } else {
                            Text(pt.emoji).font(.system(size: 34)).frame(width: 64, height: 64)
                                .background(Theme.surface, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(Theme.outline, lineWidth: 2))
                        }
                        VStack(alignment: .leading, spacing: 4) {
                            Text(pt.title).font(.headline)
                            if let p {
                                Text(p.caption.isEmpty ? "\(p.date) · \(memberName(p))" : "\(p.caption) · \(p.date)").font(.caption).foregroundStyle(Theme.muted)
                            }
                            HStack(spacing: 8) {
                                Button(p == nil ? t("📷 Ta bilde", "📷 Take photo") : t("Ta på nytt", "Retake")) { shooting = pt }
                                    .font(.subheadline.weight(.bold)).buttonStyle(.borderedProminent).tint(Theme.alpine)
                                PhotosPickerButton(task: pt) { item, task in pickedItem = item; picking = task }
                                if p != nil {
                                    Button(t("Slett", "Delete"), role: .destructive) { store.deletePhoto(p!) }.font(.subheadline.weight(.bold))
                                }
                            }
                        }
                        Spacer()
                        if p != nil { Image(systemName: "checkmark.circle.fill").foregroundStyle(Theme.good).font(.title3) }
                    }
                    .foregroundStyle(Theme.ink).padding(12).signCard(fill: p != nil ? Theme.sign.opacity(0.18) : Theme.surface)
                }
            }.padding(20)
        }
        .screenBackground().navigationTitle(t("Fotojakt", "Photo hunt"))
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
        .sheet(item: $shooting) { t in
            CameraSheet(task: t) { data in captioning = CaptionRequest(task: t, data: data) }
        }
        .sheet(item: $captioning) { c in
            CaptionSheet(task: c.task, data: c.data)
        }
        .sheet(isPresented: $showDiary) { PhotoDiarySheet() }
        .onChange(of: pickedItem) { _, item in loadPicked(item) }
    }

    private func memberName(_ p: PhotoEntry) -> String { store.members.first { $0.id == p.memberId }?.name ?? "" }

    private func loadPicked(_ item: PhotosPickerItem?) {
        guard let item, let task = picking else { return }
        picking = nil
        Task {
            if let data = try? await item.loadTransferable(type: Data.self) {
                captioning = CaptionRequest(task: task, data: data)
            }
        }
    }
}

struct PhotosPickerButton: View {
    let task: PhotoTask
    var onPick: (PhotosPickerItem?, PhotoTask) -> Void
    @State private var item: PhotosPickerItem?
    var body: some View {
        PhotosPicker(selection: $item, matching: .images) {
            Text(t("Velg fra bilder", "Choose from photos")).font(.subheadline.weight(.bold))
        }
        .onChange(of: item) { _, v in onPick(v, task); item = nil }
    }
}

struct CaptionSheet: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    let task: PhotoTask
    let data: Data
    @State private var caption = ""
    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                if let ui = UIImage(data: data) { Image(uiImage: ui).resizable().scaledToFit().frame(maxHeight: 320).clipShape(RoundedRectangle(cornerRadius: 16)) }
                Text(task.title).font(.headline)
                TextField(t("Hva er på bildet? (valgfritt)", "What's in the photo? (optional)"), text: $caption)
                    .padding(14).signCard()
                Button(t("Lagre i fotodagboka (+3 ⭐)", "Save to the photo diary (+3 ⭐)")) {
                    store.addPhoto(taskId: task.id, data: data, caption: caption.trimmingCharacters(in: .whitespaces))
                    dismiss()
                }.buttonStyle(SignButtonStyle())
                Spacer()
            }
            .padding(20)
            .navigationTitle(t("Fotojakt", "Photo hunt")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(t("Avbryt", "Cancel")) { dismiss() } } }
        }
    }
}

// MARK: - Photo diary (linked to the journal)

struct PhotoDiarySheet: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    if store.progress.photos.isEmpty {
                        Text(t("Ingen bilder ennå.", "No photos yet.")).foregroundStyle(Theme.muted)
                    }
                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                        ForEach(store.progress.photos) { p in
                            VStack(alignment: .leading, spacing: 4) {
                                if let ui = UIImage(contentsOfFile: store.photoURL(p).path) {
                                    Image(uiImage: ui).resizable().scaledToFill().frame(height: 120).frame(maxWidth: .infinity).clipped()
                                }
                                Text(PhotoData.tasks.first { $0.id == p.taskId }?.title ?? "").font(.caption2.weight(.bold)).lineLimit(2)
                                if !p.caption.isEmpty { Text(p.caption).font(.caption2).foregroundStyle(Theme.muted).lineLimit(2) }
                                Text("\(p.date) · \(store.members.first { $0.id == p.memberId }?.name ?? "")").font(.caption2).foregroundStyle(Theme.muted)
                            }
                            .foregroundStyle(Theme.ink).padding(8).signCard()
                        }
                    }
                }.padding(20)
            }
            .screenBackground()
            .navigationTitle(t("Fotodagbok", "Photo diary")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Lukk", "Close")) { dismiss() } } }
        }
    }
}
