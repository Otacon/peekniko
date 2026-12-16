// swift-tools-version: 5.9
// Generated from library-ios/Package.swift by .github/scripts/generate-package-swift.sh for Peekniko 1.1.0-alpha02. Do not edit.
import PackageDescription

let root = "library-ios/"
let core = Target.binaryTarget(name: "PeeknikoCore", url: "https://github.com/Otacon/peekniko/releases/download/1.1.0-alpha02/PeeknikoCore.xcframework.zip", checksum: "1d2a9af482d73e592fa4d918585914c5d07bbddc970b31a5d117ff9ab7a38825")

let package = Package(
    name: "Peekniko",
    platforms: [.iOS(.v17)],
    products: [
        .library(name: "Peekniko", targets: ["Peekniko"]),
    ],
    targets: [
        .target(
            name: "Peekniko",
            dependencies: ["PeeknikoCore", "PeeknikoCoreNoop"],
            path: root + "peekniko",
            swiftSettings: [.define("DEBUG", .when(configuration: .debug))]
        ),
        core,
        .target(
            name: "PeeknikoCoreNoop",
            path: root + "noop"
        ),
    ]
)
