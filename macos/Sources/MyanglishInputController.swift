import Cocoa
import InputMethodKit

@objc(MyanglishInputController)
final class MyanglishInputController: IMKInputController {
    private let runtime = AppRuntime.shared
    private var hasMarkedText = false
    private var latestCandidates: [Candidate] = []

    override func recognizedEvents(_ sender: Any!) -> Int {
        let mask: NSEvent.EventTypeMask = [.keyDown, .flagsChanged]
        return Int(mask.rawValue)
    }

    override func activateServer(_ sender: Any!) {
        super.activateServer(sender)
        runtime.activeController = self
        _ = runtime.session.reloadConfig()
    }

    override func deactivateServer(_ sender: Any!) {
        if let textInput = resolveClient(sender) {
            let action = runtime.session.commitAndReset()
            applyAction(action, to: textInput)
        } else {
            runtime.session.reset()
        }
        runtime.hideAllCandidateWindows()
        hasMarkedText = false
        latestCandidates = []
        super.deactivateServer(sender)
    }

    override func commitComposition(_ sender: Any!) {
        if let textInput = resolveClient(sender) {
            let action = runtime.session.commitAndReset()
            applyAction(action, to: textInput)
        } else {
            runtime.session.reset()
        }
        runtime.hideAllCandidateWindows()
        hasMarkedText = false
        latestCandidates = []
    }

    override func handle(_ event: NSEvent!, client sender: Any!) -> Bool {
        guard let event else { return false }
        let textInput = resolveClient(sender)

        if event.type == .flagsChanged {
            let flags = event.modifierFlags
            let shiftDown = flags.contains(.shift)
            let otherMods = flags.contains(.control) || flags.contains(.option) || flags.contains(.command)
            let capsToggled = event.keyCode == 57
            let action = runtime.session.handleModifierState(
                shiftDown: shiftDown,
                otherModifiersDown: otherMods,
                capsLockToggled: capsToggled
            )
            if let textInput {
                applyAction(action, to: textInput)
            }
            return false
        }

        guard event.type == .keyDown else { return false }

        let flags = event.modifierFlags
        let shift = flags.contains(.shift)
        let ctrl = flags.contains(.control)
        let alt = flags.contains(.option)
        let meta = flags.contains(.command)

        let (key, ch) = mapEvent(event)
        var textBeforeCursor: String? = nil
        if key == .backspace && !hasMarkedText, let textInput {
            textBeforeCursor = readTextBeforeCursor(textInput: textInput, maxChars: 32)
        }

        let action = runtime.session.handleKey(
            key: key,
            ch: ch,
            shift: shift,
            ctrl: ctrl,
            alt: alt,
            meta: meta,
            textBeforeCursor: textBeforeCursor
        )

        if let textInput {
            applyAction(action, to: textInput)
        }
        return action.handled
    }

    func commitCandidateFromPanel(index: UInt32) {
        guard let textInput = resolveClient(nil) else { return }
        let action = runtime.session.selectCandidate(index: index)
        applyAction(action, to: textInput)
    }

    // MARK: - IMKCandidates Fallback Support

    override func candidates(_ sender: Any!) -> [Any]! {
        latestCandidates.map { $0.text }
    }

    override func candidateSelected(_ candidateString: NSAttributedString!) {
        guard let str = candidateString?.string else { return }
        if let idx = latestCandidates.firstIndex(where: { $0.text == str }) {
            commitCandidateFromPanel(index: UInt32(idx))
        }
    }

    // MARK: - Input Menu

    override func menu() -> NSMenu! {
        let menu = NSMenu(title: "Myanglish")
        let mode = runtime.session.mode()
        let modeTitle = mode == .myanglish ? "Mode: Myanglish (MY)" : "Mode: English (EN)"
        let statusItem = NSMenuItem(title: modeTitle, action: nil, keyEquivalent: "")
        statusItem.isEnabled = false
        menu.addItem(statusItem)

        let toggleTitle = mode == .myanglish ? "Switch to English (EN)" : "Switch to Myanglish (MY)"
        let toggleItem = NSMenuItem(title: toggleTitle, action: #selector(toggleModeMenu(_:)), keyEquivalent: "")
        toggleItem.target = self
        menu.addItem(toggleItem)

        menu.addItem(.separator())

        let prefsItem = NSMenuItem(title: "Preferences…", action: #selector(openPreferencesMenu(_:)), keyEquivalent: ",")
        prefsItem.target = self
        menu.addItem(prefsItem)

        let clearItem = NSMenuItem(title: "Clear Personal Dictionary", action: #selector(clearPersonalMenu(_:)), keyEquivalent: "")
        clearItem.target = self
        menu.addItem(clearItem)

        return menu
    }

    @objc private func toggleModeMenu(_ sender: Any?) {
        let action = runtime.session.toggleMode()
        if let textInput = resolveClient(nil) {
            applyAction(action, to: textInput)
        }
    }

    @objc private func openPreferencesMenu(_ sender: Any?) {
        runtime.openPreferences()
    }

    @objc private func clearPersonalMenu(_ sender: Any?) {
        runtime.session.clearPersonalData()
    }

    // MARK: - Helpers

    private func resolveClient(_ sender: Any?) -> IMKTextInput? {
        if let s = sender as? IMKTextInput {
            return s
        }
        return client()
    }

    private func mapEvent(_ event: NSEvent) -> (DesktopKey, String) {
        switch event.keyCode {
        case 36, 76: return (.enter, "")
        case 49: return (.space, "")
        case 51: return (.backspace, "")
        case 53: return (.escape, "")
        case 126: return (.arrowUp, "")
        case 125: return (.arrowDown, "")
        case 123: return (.arrowLeft, "")
        case 124: return (.arrowRight, "")
        case 48: return (.tab, "")
        default:
            let s = event.characters ?? ""
            return (.char, s)
        }
    }

    private func readTextBeforeCursor(textInput: IMKTextInput, maxChars: Int) -> String? {
        let sel = textInput.selectedRange()
        guard sel.location != NSNotFound, sel.location > 0 else { return nil }
        let start = max(0, sel.location - maxChars)
        let len = sel.location - start
        guard len > 0 else { return nil }
        return textInput.attributedSubstring(from: NSRange(location: start, length: len))?.string
    }

    private func applyAction(_ action: DesktopAction, to textInput: IMKTextInput) {
        latestCandidates = action.candidates

        if action.deleteBeforeCursorUtf16 > 0 {
            let sel = textInput.selectedRange()
            let deleteLen = Int(action.deleteBeforeCursorUtf16)
            if sel.location != NSNotFound && sel.location >= deleteLen {
                let replaceRange = NSRange(location: sel.location - deleteLen, length: deleteLen)
                textInput.insertText("", replacementRange: replaceRange)
            }
        }

        if !action.commitText.isEmpty {
            textInput.insertText(
                action.commitText,
                replacementRange: NSRange(location: NSNotFound, length: NSNotFound)
            )
            hasMarkedText = false
        }

        if !action.preeditText.isEmpty {
            let attrs: [NSAttributedString.Key: Any] = [
                .underlineStyle: NSUnderlineStyle.single.rawValue,
            ]
            let marked = NSAttributedString(string: action.preeditText, attributes: attrs)
            let utf16Len = action.preeditText.utf16.count
            textInput.setMarkedText(
                marked,
                selectionRange: NSRange(location: utf16Len, length: 0),
                replacementRange: NSRange(location: NSNotFound, length: NSNotFound)
            )
            hasMarkedText = true
            showCandidates(action: action, textInput: textInput)
        } else {
            if hasMarkedText {
                textInput.setMarkedText(
                    "",
                    selectionRange: NSRange(location: 0, length: 0),
                    replacementRange: NSRange(location: NSNotFound, length: NSNotFound)
                )
                hasMarkedText = false
            }
            runtime.hideAllCandidateWindows()
        }
    }

    private func showCandidates(action: DesktopAction, textInput: IMKTextInput) {
        let cfg = runtime.session.config()
        var caretRect = NSRect.zero
        _ = textInput.attributes(forCharacterIndex: 0, lineHeightRectangle: &caretRect)

        if caretRect != .zero {
            runtime.candidatePanel.update(
                preedit: action.preeditText,
                candidates: action.candidates,
                highlightedIndex: action.highlightedIndex,
                fontSize: CGFloat(cfg.fontSize),
                caretRect: caretRect
            )
        } else if let server = runtime.server, let fallback = runtime.ensureFallbackCandidates(server: server) {
            runtime.candidatePanel.hide()
            fallback.update()
            fallback.show(kIMKLocateCandidatesBelowHint)
        } else {
            let mouse = NSEvent.mouseLocation
            let fallbackRect = NSRect(x: mouse.x, y: mouse.y, width: 1, height: 18)
            runtime.candidatePanel.update(
                preedit: action.preeditText,
                candidates: action.candidates,
                highlightedIndex: action.highlightedIndex,
                fontSize: CGFloat(cfg.fontSize),
                caretRect: fallbackRect
            )
        }
    }
}
