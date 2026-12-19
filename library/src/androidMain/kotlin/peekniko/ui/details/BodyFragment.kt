package peekniko.ui.details

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.lifecycle.Lifecycle
import peekniko.Peekniko
import peekniko.createSourceBodyViewModel
import peekniko.internal.support.FlowCollectionFragment
import peekniko.internal.support.viewById
import peekniko.internal.support.viewModels
import peekniko.library.R

internal class BodyFragment : FlowCollectionFragment(
    contentLayoutId = R.layout.fragment_network_call_body,
    resumedAndVisibleOnly = true
), MenuProvider {

    private val viewModel: SourceBodyViewModel by viewModels {
        val arguments = requireArguments()
        val transactionId = arguments.getString(ARG_TRANSACTION_ID) ?: error("Missing transaction ID")
        check(arguments.containsKey(ARG_IS_REQUEST)) { "Missing isRequest" }
        Peekniko.createSourceBodyViewModel(transactionId, isRequest = arguments.getBoolean(ARG_IS_REQUEST))
    }

    private val sourceBody: SourceBodyView by viewById(R.id.sourceBody)

    private val menuHost: MenuHost get() = (requireParentFragment() as NetworkCallDetailFragment).menuHost
    private var menuPrettyPrintState = PrettyPrintState.Unavailable

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        menuHost.addMenuProvider(this, viewLifecycleOwner, Lifecycle.State.RESUMED)
        collectInView {
            viewModel.state.collect { state -> bind(state) }
        }
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
        menuInflater.inflate(R.menu.menu_call_body, menu)
        menu.findItem(R.id.menuBodyPrettyPrint).apply {
            when (menuPrettyPrintState) {
                PrettyPrintState.Enabled -> {
                    isVisible = true
                    setIcon(R.drawable.ic_pretty_print)
                    setTitle(R.string.peekniko_menu_pretty_print_enabled)
                }

                PrettyPrintState.Disabled -> {
                    isVisible = true
                    setIcon(R.drawable.ic_pretty_print_off)
                    setTitle(R.string.peekniko_menu_pretty_print_disabled)
                }

                PrettyPrintState.Unavailable -> {
                    isVisible = false
                }
            }
        }
    }

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
        R.id.menuBodyPrettyPrint -> {
            when (menuPrettyPrintState) {
                PrettyPrintState.Enabled -> viewModel.onPrettyPrintClick(false)
                PrettyPrintState.Disabled -> viewModel.onPrettyPrintClick(true)
                PrettyPrintState.Unavailable -> Unit
            }
            true
        }

        else -> false
    }

    private fun bind(state: SourceBodyViewModel.State) {
        if (state.prettyPrintState != menuPrettyPrintState) {
            menuPrettyPrintState = state.prettyPrintState
            menuHost.invalidateMenu()
        }
        when {
            state.isLoading -> sourceBody.showLoading()
            else -> when (val content = state.content) {
                is SourceBodyViewModel.Content.Source -> sourceBody.renderText(
                    filePath = content.filePath,
                    contentType = content.contentType,
                    prettyPrint = content.prettyPrintEnabled
                )

                is SourceBodyViewModel.Content.Image -> sourceBody.renderImage(content.filePath)
                is SourceBodyViewModel.Content.Error -> sourceBody.renderMessage(content.text)
                null -> sourceBody.showEmpty()
            }
        }
    }

    companion object {
        private const val ARG_TRANSACTION_ID = "transaction_id"
        private const val ARG_IS_REQUEST = "is_request"

        fun newInstance(transactionId: String, isRequest: Boolean) = BodyFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_TRANSACTION_ID, transactionId)
                putBoolean(ARG_IS_REQUEST, isRequest)
            }
        }
    }

}
