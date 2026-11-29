import AppKit
import CoreGraphics
import Darwin

func fail(_ message: String) -> Never {
    FileHandle.standardError.write(Data((message + "\n").utf8))
    exit(1)
}

let args = CommandLine.arguments
if args.count != 4 {
    fail("Usage: native-input PID down|up|activate KEY")
}
guard let pid = Int32(args[1]), CGPreflightPostEventAccess() else {
    fail("macOS denied CoreGraphics input or the target PID is invalid")
}
guard let app = NSRunningApplication(processIdentifier: pid), !app.isTerminated else {
    fail("The Minecraft process is no longer running")
}

if args[2] == "activate" || (args[2] == "down" && !app.isActive) {
    _ = app.activate(options: [])
    for _ in 0..<25 {
        if app.isActive { break }
        Thread.sleep(forTimeInterval: 0.04)
    }
    if !app.isActive {
        fail("Could not activate the Minecraft game window")
    }
}

if args[2] == "activate" { exit(0) }
guard ["down", "up"].contains(args[2]) else {
    fail("Invalid key action: " + args[2])
}

let keyCodes: [String: CGKeyCode] = [
    "A": 0, "S": 1, "D": 2, "G": 5, "W": 13, "R": 15, "SPACE": 49,
    "CTRL": 38, "SHIFT": 40, "MOUSE_LEFT": 32, "MOUSE_RIGHT": 34,
]
guard let code = keyCodes[args[3]], let source = CGEventSource(stateID: .privateState),
      let event = CGEvent(keyboardEventSource: source, virtualKey: code, keyDown: args[2] == "down") else {
    fail("Unsupported Minecraft test key: " + args[3])
}
event.flags = []
event.postToPid(pid)
