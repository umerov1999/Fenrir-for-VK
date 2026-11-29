package dev.ragnarok.fenrir.fragment.feed.feedbanned

import android.os.Bundle
import dev.ragnarok.fenrir.Extra
import dev.ragnarok.fenrir.R
import dev.ragnarok.fenrir.fragment.absownerslist.AbsOwnersListFragment
import dev.ragnarok.fenrir.fragment.absownerslist.ISimpleOwnersView
import dev.ragnarok.fenrir.modalbottomsheetdialogfragment.ModalBottomSheetDialogFragment
import dev.ragnarok.fenrir.modalbottomsheetdialogfragment.OptionRequest
import dev.ragnarok.fenrir.model.Owner

class FeedBannedFragment : AbsOwnersListFragment<FeedBannedPresenter, ISimpleOwnersView>() {
    override fun getPresenterFactory(saveInstanceState: Bundle?) = FeedBannedPresenter(
        requireArguments().getLong(Extra.ACCOUNT_ID),
        saveInstanceState
    )

    override fun onLongClick(owner: Owner): Boolean {
        ModalBottomSheetDialogFragment.Builder()
            .add(
                OptionRequest(
                    1,
                    getString(R.string.delete),
                    R.drawable.ic_outline_delete,
                    true
                )
            )
            .header(
                owner.fullName,
                R.drawable.person,
                owner.get100photoOrSmaller()
            )
            .columns(1)
            .show(
                childFragmentManager,
                "ban_options"
            ) { _, option ->
                if (option.id == 1) {
                    presenter?.fireRemove(owner)
                }
            }
        return true
    }

    override fun hasToolbar(): Boolean {
        return true
    }

    override fun needShowCount(): Boolean {
        return true
    }

    companion object {
        fun newInstance(args: Bundle?): FeedBannedFragment {
            val fragment = FeedBannedFragment()
            fragment.arguments = args
            return fragment
        }

        fun buildArgs(
            accountId: Long
        ): Bundle {
            val bundle = Bundle()
            bundle.putLong(Extra.ACCOUNT_ID, accountId)
            return bundle
        }
    }
}
