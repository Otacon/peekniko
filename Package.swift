// swift-tools-version: 5.9
// Generated from library-ios/Package.swift by .github/scripts/generate-package-swift.sh for Peekniko 1.1.0-alpha01. Do not edit.
import PackageDescription

let root = "library-ios/"
let core = Target.binaryTarget(name: "PeeknikoCore", url: "https://github.com/Otacon/peekniko/releases/download/1.1.0-alpha01/PeeknikoCore.xcframework.zip", checksum: "84762037bb0b8dcd1b0e0a1a8b7afa74d2e303096f936105fce1aa92a30b65b6")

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
