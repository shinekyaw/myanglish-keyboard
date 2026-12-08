import Cocoa
import InputMethodKit

let kConnectionName = "Myanglish_Connection"

let app = NSApplication.shared
guard let bundleID = Bundle.main.bundleIdentifier else {
    fatalError("Missing CFBundleIdentifier in Info.plist")
}

let server = IMKServer(name: kConnectionName, bundleIdentifier: bundleID)
AppRuntime.shared.server = server

_ = MyanglishInputController.self

app.run()
