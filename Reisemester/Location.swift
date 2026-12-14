import Foundation
import CoreLocation
import AVFoundation
import Observation

func haversineKm(_ lat1: Double, _ lon1: Double, _ lat2: Double, _ lon2: Double) -> Double {
    let r = 6371.0
    func rad(_ d: Double) -> Double { d * .pi / 180 }
    let dLat = rad(lat2 - lat1), dLon = rad(lon2 - lon1)
    let a = pow(sin(dLat / 2), 2) + cos(rad(lat1)) * cos(rad(lat2)) * pow(sin(dLon / 2), 2)
    return 2 * r * asin(sqrt(a))
}

/// One-shot position lookup (while the app is open).
@Observable
final class LocationFetcher: NSObject, CLLocationManagerDelegate {
    enum State: Equatable { case idle, working, got(Double, Double), denied, failed }
    var state: State = .idle
    private let manager = CLLocationManager()

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
    }

    func request() {
        state = .working
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .denied, .restricted: state = .denied
        default: manager.requestLocation()
        }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        Task { @MainActor in
            guard self.state == .working else { return }
            switch status {
            case .denied, .restricted: self.state = .denied
            case .authorizedAlways, .authorizedWhenInUse: self.manager.requestLocation()
            default: break
            }
        }
    }
    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let l = locations.last else { return }
        let lat = l.coordinate.latitude, lon = l.coordinate.longitude
        Task { @MainActor in self.state = .got(lat, lon) }
    }
    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in self.state = .failed }
    }
}

enum Geo {
    /// The route country whose box contains the point (smallest box wins, so Luxembourg beats Germany).
    static func detectCountry(lat: Double, lon: Double, among countries: [Country]) -> Country? {
        countries
            .filter { lat >= $0.latMin && lat <= $0.latMax && lon >= $0.lonMin && lon <= $0.lonMax }
            .min { ($0.latMax - $0.latMin) * ($0.lonMax - $0.lonMin) < ($1.latMax - $1.latMin) * ($1.lonMax - $1.lonMin) }
    }
}

@MainActor
enum Speaker {
    private static let synth = AVSpeechSynthesizer()
    static func greet(_ c: Country) {
        synth.stopSpeaking(at: .immediate)
        let u = AVSpeechUtterance(string: c.speechPhrase)
        u.voice = AVSpeechSynthesisVoice(language: c.speechLang)
        u.rate = AVSpeechUtteranceDefaultSpeechRate * 0.85
        synth.speak(u)
    }
}
