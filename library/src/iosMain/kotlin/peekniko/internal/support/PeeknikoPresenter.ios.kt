package peekniko.internal.support

import platform.UIKit.UIApplication
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

@OptIn(ExperimentalNativeApi::class)
internal object PeeknikoPresenter {
    private var presented: WeakReference<UIViewController>? = null

    /** Builds the inspector UI; registered by the Swift package (`PeeknikoSwiftUI.install()`). */
    var viewControllerFactory: ((onClose: () -> Unit) -> UIViewController)? = null

    fun present(from: UIViewController?) {
        if (presented?.value?.presentingViewController != null) return
        val presenter = from ?: topViewController() ?: return
        val factory = viewControllerFactory ?: run {
            println("Peekniko: no UI installed. Call PeeknikoSwiftUI.install() when the app starts.")
            return
        }
        val controller = factory(::dismiss)
        controller.modalPresentationStyle = UIModalPresentationFullScreen
        presented = WeakReference(controller)
        presenter.presentViewController(controller, animated = true, completion = null)
    }

    private fun dismiss() {
        presented?.value?.dismissViewControllerAnimated(true, completion = null)
        presented = null
    }

    private fun topViewController(): UIViewController? {
        val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        val scene = scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
            ?: scenes.firstOrNull()
        val windows = scene?.windows.orEmpty().filterIsInstance<UIWindow>()
        val window = windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull()
        var top = window?.rootViewController ?: return null
        while (true) {
            top = top.presentedViewController ?: return top
        }
    }
}
