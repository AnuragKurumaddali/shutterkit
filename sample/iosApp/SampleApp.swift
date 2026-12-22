// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

import SampleShared
import SwiftUI

@main
struct SampleApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeView().ignoresSafeArea()
        }
    }
}

private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
