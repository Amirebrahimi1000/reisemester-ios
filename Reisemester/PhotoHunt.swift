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
    static let tasks: [PhotoTask] = [
        PhotoTask(id: "ukjent-ord", emoji: "🔤", title: "Et skilt med et ord du ikke forstår", modes: nil),
        PhotoTask(id: "kirke", emoji: "⛪", title: "En kirke med løktårn", modes: nil),
        PhotoTask(id: "rar-bygning", emoji: "🏰", title: "Den rareste bygningen du ser", modes: nil),
        PhotoTask(id: "skilt", emoji: "🚗", title: "Et bilskilt fra et annet land", modes: [.car, .bus]),
        PhotoTask(id: "stasjon", emoji: "🚉", title: "En togstasjon", modes: [.train, .foot]),
        PhotoTask(id: "tog", emoji: "🚆", title: "Et tog – gjerne i fart!", modes: [.train]),
        PhotoTask(id: "fly", emoji: "✈️", title: "Et fly på himmelen eller bakken", modes: [.plane]),
        PhotoTask(id: "flyplass", emoji: "🛫", title: "Noe på flyplassen", modes: [.plane]),
        PhotoTask(id: "havn", emoji: "⚓", title: "En havn og en båt", modes: [.boat]),
        PhotoTask(id: "bru", emoji: "🌉", title: "Den lengste brua dere krysser", modes: nil),
        PhotoTask(id: "mat", emoji: "🍽️", title: "Noe godt dere spiser", modes: nil),
        PhotoTask(id: "dyr", emoji: "🐄", title: "Et dyr som beiter eller går fritt", modes: nil),
        PhotoTask(id: "utsikt", emoji: "🏔️", title: "Utsikten dere stopper for", modes: nil),
        PhotoTask(id: "familien", emoji: "🤳", title: "Hele familien – smil!", modes: nil),
        PhotoTask(id: "skilter", emoji: "🪧", title: "Et morsomt eller rart skilt", modes: nil),
    ]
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
        let f = DateFormatter(); f.locale = Locale(identifier: "nb_NO"); f.dateFormat = "d. MMMM"
        let entry = PhotoEntry(id: id, taskId: taskId, caption: caption, date: f.string(from: Date()), memberId: activeMemberId)
        if let old = photo(for: taskId) {
            try? FileManager.default.removeItem(at: photoURL(old))
            progress.photos.removeAll { $0.taskId == taskId }
        }
        try? data.write(to: photoDir.appendingPathComponent(entry.fileName))
        progress.photos.insert(entry, at: 0)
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
                        Text("Kameraet er avslått").font(.headline)
                        Text("Slå på kamera i Innstillinger, eller bruk «Velg fra bilder» i stedet.").font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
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
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Lukk") { dismiss() } } }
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
                Text("Ta bilder av ting på reisen. Hvert bilde gir 3 ⭐ og havner i fotodagboka. Bildene blir på telefonen.")
                    .font(.subheadline).foregroundStyle(Theme.muted)
                let found = tasks.filter { store.photo(for: $0.id) != nil }.count
                HStack {
                    Text("\(found) av \(tasks.count) bilder").font(.headline.weight(.heavy))
                    Spacer()
                    if found > 0 { Button("Se fotodagboka") { showDiary = true }.font(.subheadline.weight(.bold)) }
                }
                ForEach(tasks) { t in
                    let p = store.photo(for: t.id)
                    HStack(alignment: .top, spacing: 12) {
                        if let p, let ui = UIImage(contentsOfFile: store.photoURL(p).path) {
                            Image(uiImage: ui).resizable().scaledToFill().frame(width: 64, height: 64).clipShape(RoundedRectangle(cornerRadius: 12))
                        } else {
                            Text(t.emoji).font(.system(size: 34)).frame(width: 64, height: 64)
                                .background(Theme.surface, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(Theme.outline, lineWidth: 2))
                        }
                        VStack(alignment: .leading, spacing: 4) {
                            Text(t.title).font(.headline)
                            if let p {
                                Text(p.caption.isEmpty ? "\(p.date) · \(memberName(p))" : "\(p.caption) · \(p.date)").font(.caption).foregroundStyle(Theme.muted)
                            }
                            HStack(spacing: 8) {
                                Button(p == nil ? "📷 Ta bilde" : "Ta på nytt") { shooting = t }
                                    .font(.subheadline.weight(.bold)).buttonStyle(.borderedProminent).tint(Theme.alpine)
                                PhotosPickerButton(task: t) { item, task in pickedItem = item; picking = task }
                                if p != nil {
                                    Button("Slett", role: .destructive) { store.deletePhoto(p!) }.font(.subheadline.weight(.bold))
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
        .screenBackground().navigationTitle("Fotojakt")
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
            Text("Velg fra bilder").font(.subheadline.weight(.bold))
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
                TextField("Hva er på bildet? (valgfritt)", text: $caption)
                    .padding(14).signCard()
                Button("Lagre i fotodagboka (+3 ⭐)") {
                    store.addPhoto(taskId: task.id, data: data, caption: caption.trimmingCharacters(in: .whitespaces))
                    dismiss()
                }.buttonStyle(SignButtonStyle())
                Spacer()
            }
            .padding(20)
            .navigationTitle("Fotojakt").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Avbryt") { dismiss() } } }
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
                        Text("Ingen bilder ennå.").foregroundStyle(Theme.muted)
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
            .navigationTitle("Fotodagbok").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Lukk") { dismiss() } } }
        }
    }
}
