import Cocoa

final class PreferencesWindowController: NSWindowController {
    private unowned let runtime: AppRuntime

    private let shortcutPopup = NSPopUpButton()
    private let maxCandidatesPopup = NSPopUpButton()
    private let fontSizeSlider = NSSlider(value: 15, minValue: 12, maxValue: 24, target: nil, action: nil)
    private let fontSizeValueLabel = NSTextField(labelWithString: "15 pt")
    private let smartJoinCheck = NSButton(checkboxWithTitle: "Smart Join (Space commits Myanmar without trailing space)", target: nil, action: nil)
    private let smartUndoCheck = NSButton(checkboxWithTitle: "Smart Undo-Commit (Immediate Backspace restores Myanglish)", target: nil, action: nil)
    private let myanmarPunctCheck = NSButton(checkboxWithTitle: "Map '.' and ',' to Myanmar '။' and '၊' in Myanglish mode", target: nil, action: nil)

    init(runtime: AppRuntime) {
        self.runtime = runtime
        let window = NSWindow(
            contentRect: NSRect(x: 0, y: 0, width: 470, height: 350),
            styleMask: [.titled, .closable, .miniaturizable],
            backing: .buffered,
            defer: false
        )
        window.title = "Myanglish Keyboard Preferences"
        window.center()
        super.init(window: window)
        setupUI()
        loadFromSession()
    }

    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override func showWindow(_ sender: Any?) {
        loadFromSession()
        super.showWindow(sender)
    }

    private func setupUI() {
        guard let contentView = window?.contentView else { return }

        shortcutPopup.addItems(withTitles: [
            "Shift Tap (Recommended)",
            "Ctrl + Shift + Space",
            "Caps Lock Tap",
            "Disabled (Use macOS Input Menu)",
        ])
        shortcutPopup.target = self
        shortcutPopup.action = #selector(settingsChanged)

        for n in 3...9 {
            maxCandidatesPopup.addItem(withTitle: "\(n) candidates")
        }
        maxCandidatesPopup.target = self
        maxCandidatesPopup.action = #selector(settingsChanged)

        fontSizeSlider.numberOfTickMarks = 13
        fontSizeSlider.allowsTickMarkValuesOnly = true
        fontSizeSlider.target = self
        fontSizeSlider.action = #selector(settingsChanged)

        smartJoinCheck.target = self
        smartJoinCheck.action = #selector(settingsChanged)
        smartUndoCheck.target = self
        smartUndoCheck.action = #selector(settingsChanged)
        myanmarPunctCheck.target = self
        myanmarPunctCheck.action = #selector(settingsChanged)

        let clearButton = NSButton(title: "Clear Personal Dictionary…", target: self, action: #selector(clearPersonalData))
        clearButton.bezelStyle = .rounded

        let fontRow = NSStackView(views: [fontSizeSlider, fontSizeValueLabel])
        fontRow.orientation = .horizontal
        fontRow.spacing = 10
        fontSizeValueLabel.widthAnchor.constraint(equalToConstant: 48).isActive = true

        let grid = NSGridView(views: [
            [NSTextField(labelWithString: "Mode Toggle Shortcut:"), shortcutPopup],
            [NSTextField(labelWithString: "Max Candidates:"), maxCandidatesPopup],
            [NSTextField(labelWithString: "Candidate Font Size:"), fontRow],
        ])
        grid.rowSpacing = 12
        grid.columnSpacing = 12
        grid.column(at: 0).xPlacement = .trailing

        let noteLabel = NSTextField(wrappingLabelWithString:
            "Tip: Add Myanglish under System Settings → Keyboard → Input Sources → Burmese → Myanglish.")
        noteLabel.font = NSFont.systemFont(ofSize: 11)
        noteLabel.textColor = .secondaryLabelColor

        let root = NSStackView(views: [
            grid,
            smartJoinCheck,
            smartUndoCheck,
            myanmarPunctCheck,
            clearButton,
            noteLabel,
        ])
        root.orientation = .vertical
        root.alignment = .leading
        root.spacing = 14
        root.translatesAutoresizingMaskIntoConstraints = false
        contentView.addSubview(root)

        NSLayoutConstraint.activate([
            root.leadingAnchor.constraint(equalTo: contentView.leadingAnchor, constant: 22),
            root.trailingAnchor.constraint(equalTo: contentView.trailingAnchor, constant: -22),
            root.topAnchor.constraint(equalTo: contentView.topAnchor, constant: 20),
            root.bottomAnchor.constraint(lessThanOrEqualTo: contentView.bottomAnchor, constant: -20),
        ])
    }

    private func loadFromSession() {
        let cfg = runtime.session.reloadConfig()
        let shortcutIdx: Int
        switch cfg.toggleShortcut {
        case .shiftTap: shortcutIdx = 0
        case .ctrlShiftSpace: shortcutIdx = 1
        case .capsLockTap: shortcutIdx = 2
        case .none: shortcutIdx = 3
        }
        shortcutPopup.selectItem(at: shortcutIdx)

        let candIdx = max(0, min(6, Int(cfg.maxCandidates) - 3))
        maxCandidatesPopup.selectItem(at: candIdx)

        fontSizeSlider.integerValue = Int(cfg.fontSize)
        fontSizeValueLabel.stringValue = "\(cfg.fontSize) pt"

        smartJoinCheck.state = cfg.smartJoin ? .on : .off
        smartUndoCheck.state = cfg.smartUndoCommit ? .on : .off
        myanmarPunctCheck.state = cfg.myanmarPunctuation ? .on : .off
    }

    @objc private func settingsChanged() {
        let shortcut: ToggleShortcut
        switch shortcutPopup.indexOfSelectedItem {
        case 1: shortcut = .ctrlShiftSpace
        case 2: shortcut = .capsLockTap
        case 3: shortcut = .none
        default: shortcut = .shiftTap
        }

        let maxCands = UInt32(maxCandidatesPopup.indexOfSelectedItem + 3)
        let fontSize = UInt32(fontSizeSlider.integerValue)
        fontSizeValueLabel.stringValue = "\(fontSize) pt"

        let updated = DesktopConfig(
            maxCandidates: maxCands,
            smartJoin: smartJoinCheck.state == .on,
            smartUndoCommit: smartUndoCheck.state == .on,
            myanmarPunctuation: myanmarPunctCheck.state == .on,
            toggleShortcut: shortcut,
            fontSize: fontSize
        )
        runtime.session.updateConfig(config: updated)
    }

    @objc private func clearPersonalData() {
        let alert = NSAlert()
        alert.messageText = "Clear Personal Dictionary?"
        alert.informativeText = "This removes locally learned Myanglish word rankings and bigrams."
        alert.addButton(withTitle: "Clear")
        alert.addButton(withTitle: "Cancel")
        alert.alertStyle = .warning
        if alert.runModal() == .alertFirstButtonReturn {
            runtime.session.clearPersonalData()
        }
    }
}
