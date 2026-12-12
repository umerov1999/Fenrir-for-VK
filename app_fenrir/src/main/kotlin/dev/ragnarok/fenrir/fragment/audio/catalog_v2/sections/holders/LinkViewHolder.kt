package dev.ragnarok.fenrir.fragment.audio.catalog_v2.sections.holders

import android.app.Activity
import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.squareup.picasso3.Transformation
import dev.ragnarok.fenrir.Constants
import dev.ragnarok.fenrir.R
import dev.ragnarok.fenrir.link.LinkHelper.openUrl
import dev.ragnarok.fenrir.model.AbsModel
import dev.ragnarok.fenrir.model.catalog_v2_audio.CatalogV2Link
import dev.ragnarok.fenrir.picasso.PicassoInstance
import dev.ragnarok.fenrir.place.PlaceFactory
import dev.ragnarok.fenrir.settings.CurrentTheme
import dev.ragnarok.fenrir.settings.Settings
import dev.ragnarok.fenrir.util.Utils
import dev.ragnarok.fenrir.util.ViewUtils.displayAvatar

class LinkViewHolder(itemView: View) : IViewHolder(itemView) {
    val ivImage: ImageView = itemView.findViewById(R.id.item_link_pic)
    val tvTitle: TextView = itemView.findViewById(R.id.item_link_name)
    val tvDescription: TextView = itemView.findViewById(R.id.item_link_description)

    private val transformation: Transformation by lazy {
        CurrentTheme.createTransformationForAvatar()
    }

    override fun bind(position: Int, itemDataHolder: AbsModel, listContentType: String?) {
        val item = itemDataHolder as CatalogV2Link
        if (item.title.isNullOrEmpty()) tvTitle.visibility = View.INVISIBLE else {
            tvTitle.visibility = View.VISIBLE
            tvTitle.text = item.title
        }
        if (item.subtitle.isNullOrEmpty()) tvDescription.visibility =
            View.INVISIBLE else {
            tvDescription.visibility = View.VISIBLE
            tvDescription.text = item.subtitle
        }
        if (item.parentLayout == "categories_list") {
            ivImage.layoutParams.width = Utils.dp(55f)
            ivImage.layoutParams.height = Utils.dp(55f)
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            tvDescription.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            Utils.setTint(ivImage, CurrentTheme.getColorPrimary(ivImage.context))
            if (item.preview_photo != null) {
                displayAvatar(ivImage, null, item.preview_photo, Constants.PICASSO_TAG)
            } else {
                PicassoInstance.with().cancelRequest(ivImage)
                ivImage.setImageResource(R.drawable.ic_avatar_unknown)
            }
        } else {
            if (listContentType == "links") {
                ivImage.layoutParams.width = Utils.dp(65f)
                ivImage.layoutParams.height = Utils.dp(65f)
            } else {
                ivImage.layoutParams.width = Utils.dp(80f)
                ivImage.layoutParams.height = Utils.dp(80f)
            }
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            tvDescription.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            ivImage.imageTintList = null
            if (item.preview_photo != null) {
                displayAvatar(ivImage, transformation, item.preview_photo, Constants.PICASSO_TAG)
            } else {
                PicassoInstance.with().cancelRequest(ivImage)
                ivImage.setImageResource(R.drawable.ic_avatar_unknown)
            }
        }
        itemView.setOnClickListener {
            if (itemView.context is Activity) {
                when {
                    PATTERN_CATALOG_V2_SAVED.containsMatchIn(item.url.orEmpty()) -> {
                        val accountId = Settings.get().accounts().current
                        PlaceFactory.getAudiosLocalPlace(accountId).tryOpenWith(itemView.context)
                    }

                    PATTERN_CATALOG_V2_MY_PLAYLIST.containsMatchIn(item.url.orEmpty()) -> {
                        val accountId = Settings.get().accounts().current
                        PlaceFactory.getAudioPlaylistsPlace(accountId, accountId)
                            .tryOpenWith(itemView.context)
                    }

                    else -> {
                        openUrl(
                            itemView.context as Activity,
                            Settings.get().accounts().current,
                            item.url
                        )
                    }
                }
            }
        }
    }

    companion object {
        private val PATTERN_CATALOG_V2_MY_PLAYLIST: Regex =
            Regex("vk\\.(?:ru|com|me)(?:/|)audio(?:/|)\\?catalog=(my_playlists|my_albums)")
        private val PATTERN_CATALOG_V2_SAVED: Regex =
            Regex("vk\\.(?:ru|com|me)(?:/|)audio_offline")
    }

    class Fabric : ViewHolderFabric {
        override fun create(view: View): IViewHolder {
            return LinkViewHolder(
                view
            )
        }

        override fun getLayout(): Int {
            return R.layout.item_catalog_v2_link
        }
    }
}
