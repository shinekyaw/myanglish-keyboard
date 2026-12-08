import Cocoa

private final class CandidateRowView: NSView {
    var index: UInt32 = 0
    var onClick: ((UInt32) -> Void)?
    private let numberLabel = NSTextField(labelWithString: "")
    private let textLabel = NSTextField(labelWithString: "")
    private let badgeLabel = NSTextField(labelWithString: "")
    private var isHighlightedRow = false

    override init(frame frameRect: NSRect) {
        super.init(frame: frameRect)
        wantsLayer = true
        layer?.cornerRadius = 6

        numberLabel.font = NSFont.monospacedDigitSystemFont(ofSize: 11, weight: .semibold)
        numberLabel.alignment = .center
        numberLabel.setContentHuggingPriority(.required, for: .horizontal)

        textLabel.lineBreakMode = .byTruncatingTail
        textLabel.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)

        badgeLabel.font = NSFont.systemFont(ofSize: 10, weight: .medium)
        badgeLabel.alignment = .right
        badgeLabel.setContentHuggingPriority(.required, for: .horizontal)

        let stack = NSStackView(views: [numberLabel, textLabel, badgeLabel])
        stack.orientation = .horizontal
        stack.alignment = .centerY
        stack.spacing = 8
        stack.translatesAutoresizingMaskIntoConstraints = false
        addSubview(stack)

        NSLayoutConstraint.activate([
            stack.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 8),
            stack.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -8),
            stack.topAnchor.constraint(equalTo: topAnchor, constant: 4),
            stack.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -4),
            numberLabel.widthAnchor.constraint(greaterThanOrEqualToConstant: 14),
        ])
    }

    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    func configure(
        index: UInt32,
        candidate: Candidate,
        highlighted: Bool,
        fontSize: CGFloat,
        myanmarFont: NSFont
    ) {
        self.index = index
        self.isHighlightedRow = highlighted
        numberLabel.stringValue = "\(index + 1)"
        textLabel.stringValue = candidate.text
        textLabel.font = candidate.isEnglish ? NSFont.systemFont(ofSize: fontSize, weight: .regular) : myanmarFont
        badgeLabel.stringValue = candidate.isEnglish ? "EN" : ""
        badgeLabel.isHidden = !candidate.isEnglish
        updateColors()
    }

    override func viewDidChangeEffectiveAppearance() {
        super.viewDidChangeEffectiveAppearance()
        updateColors()
    }

    private func updateColors() {
        let isDark = effectiveAppearance.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua
        if isHighlightedRow {
            let accent = NSColor(calibratedRed: 0.0, green: 0.42, blue: 0.38, alpha: isDark ? 0.85 : 0.92)
            layer?.backgroundColor = accent.cgColor
            numberLabel.textColor = .white.withAlphaComponent(0.85)
            textLabel.textColor = .white
            badgeLabel.textColor = .white.withAlphaComponent(0.8)
        } else {
            layer?.backgroundColor = NSColor.clear.cgColor
            numberLabel.textColor = .secondaryLabelColor
            textLabel.textColor = .labelColor
            badgeLabel.textColor = .tertiaryLabelColor
        }
    }

    override func mouseDown(with event: NSEvent) {
        onClick?(index)
    }
}

final class CandidatePanelController {
    var onSelectCandidate: ((UInt32) -> Void)?

    private let panel: NSPanel
    private let containerView = NSVisualEffectView()
    private let headerLabel = NSTextField(labelWithString: "")
    private let modeBadge = NSTextField(labelWithString: "MY")
    private let rowsStack = NSStackView()
    private var rowViews: [CandidateRowView] = []

    init() {
        panel = NSPanel(
            contentRect: NSRect(x: 0, y: 0, width: 220, height: 120),
            styleMask: [.nonactivatingPanel, .borderless],
            backing: .buffered,
            defer: false
        )
        panel.isFloatingPanel = true
        panel.level = NSWindow.Level(rawValue: Int(CGWindowLevelForKey(.popUpMenuWindow)) + 2)
        panel.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary, .ignoresCycle]
        panel.isOpaque = false
        panel.backgroundColor = .clear
        panel.hasShadow = true
        panel.ignoresMouseEvents = false

        containerView.material = .popover
        containerView.state = .active
        containerView.blendingMode = .behindWindow
        containerView.wantsLayer = true
        containerView.layer?.cornerRadius = 10
        containerView.layer?.borderWidth = 0.5
        containerView.layer?.borderColor = NSColor.separatorColor.cgColor

        headerLabel.font = NSFont.monospacedSystemFont(ofSize: 11, weight: .medium)
        headerLabel.textColor = .secondaryLabelColor
        headerLabel.lineBreakMode = .byTruncatingHead

        modeBadge.font = NSFont.systemFont(ofSize: 10, weight: .bold)
        modeBadge.textColor = NSColor(calibratedRed: 0.0, green: 0.42, blue: 0.38, alpha: 1.0)
        modeBadge.alignment = .right
        modeBadge.setContentHuggingPriority(.required, for: .horizontal)

        let headerRow = NSStackView(views: [headerLabel, modeBadge])
        headerRow.orientation = .horizontal
        headerRow.alignment = .centerY
        headerRow.spacing = 8

        let divider = NSBox()
        divider.boxType = .separator

        rowsStack.orientation = .vertical
        rowsStack.alignment = .leading
        rowsStack.spacing = 2

        let rootStack = NSStackView(views: [headerRow, divider, rowsStack])
        rootStack.orientation = .vertical
        rootStack.alignment = .leading
        rootStack.spacing = 6
        rootStack.translatesAutoresizingMaskIntoConstraints = false

        containerView.addSubview(rootStack)
        panel.contentView = containerView

        NSLayoutConstraint.activate([
            rootStack.leadingAnchor.constraint(equalTo: containerView.leadingAnchor, constant: 8),
            rootStack.trailingAnchor.constraint(equalTo: containerView.trailingAnchor, constant: -8),
            rootStack.topAnchor.constraint(equalTo: containerView.topAnchor, constant: 7),
            rootStack.bottomAnchor.constraint(equalTo: containerView.bottomAnchor, constant: -7),
            headerRow.widthAnchor.constraint(equalTo: rootStack.widthAnchor),
            divider.widthAnchor.constraint(equalTo: rootStack.widthAnchor),
            rowsStack.widthAnchor.constraint(equalTo: rootStack.widthAnchor),
        ])
    }

    func update(
        preedit: String,
        candidates: [Candidate],
        highlightedIndex: UInt32,
        fontSize: CGFloat,
        caretRect: NSRect
    ) {
        guard !preedit.isEmpty, !candidates.isEmpty else {
            hide()
            return
        }

        headerLabel.stringValue = preedit
        let myanmarFont = resolveMyanmarFont(size: fontSize)

        while rowViews.count < candidates.count {
            let row = CandidateRowView(frame: .zero)
            row.onClick = { [weak self] idx in
                self?.onSelectCandidate?(idx)
            }
            rowViews.append(row)
            rowsStack.addArrangedSubview(row)
            row.widthAnchor.constraint(equalTo: rowsStack.widthAnchor).isActive = true
        }

        for (idx, row) in rowViews.enumerated() {
            if idx < candidates.count {
                row.isHidden = false
                row.configure(
                    index: UInt32(idx),
                    candidate: candidates[idx],
                    highlighted: idx == Int(highlightedIndex),
                    fontSize: fontSize,
                    myanmarFont: myanmarFont
                )
            } else {
                row.isHidden = true
            }
        }

        containerView.layoutSubtreeIfNeeded()
        let fitting = containerView.fittingSize
        let width = max(210, min(360, fitting.width + 16))
        let height = fitting.height

        let origin = computeOrigin(caretRect: caretRect, panelSize: NSSize(width: width, height: height))
        panel.setFrame(NSRect(origin: origin, size: NSSize(width: width, height: height)), display: true)
        panel.orderFrontRegardless()
    }

    func hide() {
        panel.orderOut(nil)
    }

    private func computeOrigin(caretRect: NSRect, panelSize: NSSize) -> NSPoint {
        let targetScreen = NSScreen.screens.first(where: { $0.frame.intersects(caretRect) })
            ?? NSScreen.main
            ?? NSScreen.screens.first
        let visible = targetScreen?.visibleFrame ?? NSRect(x: 0, y: 0, width: 1280, height: 800)

        var x = caretRect.origin.x
        var y = caretRect.origin.y - panelSize.height - 6

        if y < visible.minY {
            // Flip above caret line when near bottom edge
            y = caretRect.maxY + 6
        }
        if y + panelSize.height > visible.maxY {
            y = visible.maxY - panelSize.height - 4
        }
        if x + panelSize.width > visible.maxX {
            x = visible.maxX - panelSize.width - 4
        }
        if x < visible.minX {
            x = visible.minX + 4
        }
        return NSPoint(x: x, y: y)
    }

    private func resolveMyanmarFont(size: CGFloat) -> NSFont {
        for name in ["Noto Sans Myanmar", "Myanmar Sangam MN", "Myanmar MN"] {
            if let f = NSFont(name: name, size: size) {
                return f
            }
        }
        return NSFont.systemFont(ofSize: size, weight: .regular)
    }
}
