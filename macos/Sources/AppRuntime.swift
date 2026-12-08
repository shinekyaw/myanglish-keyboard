import Cocoa
import InputMethodKit

final class AppRuntime {
    static let shared = AppRuntime()

    let storageDir: String
    let session: DesktopSession
    let candidatePanel = CandidatePanelController()
    lazy var preferencesController = PreferencesWindowController(runtime: self)
    var server: IMKServer?
    weak var activeController: MyanglishInputController?
    private var imkCandidatesFallback: IMKCandidates?

    private init() {
        let appSupport = FileManager.default.urls(
            for: .applicationSupportDirectory,
            in: .userDomainMask
        ).first ?? URL(fileURLWithPath: NSHomeDirectory()).appendingPathComponent("Library/Application Support")
        let dir = appSupport.appendingPathComponent("Myanglish", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        self.storageDir = dir.path
        self.session = DesktopSession(storageDir: dir.path)

        candidatePanel.onSelectCandidate = { [weak self] index in
            self?.activeController?.commitCandidateFromPanel(index: index)
        }
    }

    func ensureFallbackCandidates(server: IMKServer) -> IMKCandidates? {
        if imkCandidatesFallback == nil {
            imkCandidatesFallback = IMKCandidates(server: server, panelType: kIMKSingleColumnScrollingCandidatePanel)
        }
        return imkCandidatesFallback
    }

    func hideAllCandidateWindows() {
        candidatePanel.hide()
        imkCandidatesFallback?.hide()
    }

    func openPreferences() {
        NSApp.activate(ignoringOtherApps: true)
        preferencesController.showWindow(nil)
        preferencesController.window?.makeKeyAndOrderFront(nil)
    }
}
