package dev.ragnarok.fenrir.fragment.audio.audios

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.textfield.TextInputEditText
import dev.ragnarok.fenrir.Extra
import dev.ragnarok.fenrir.R
import dev.ragnarok.fenrir.activity.ActivityFeatures
import dev.ragnarok.fenrir.activity.ActivityUtils.supportToolbarFor
import dev.ragnarok.fenrir.activity.MainActivity
import dev.ragnarok.fenrir.activity.SendAttachmentsActivity.Companion.startForSendAttachments
import dev.ragnarok.fenrir.fragment.base.BaseMvpFragment
import dev.ragnarok.fenrir.fragment.base.horizontal.HorizontalPlaylistAdapter
import dev.ragnarok.fenrir.fragment.search.SearchContentType
import dev.ragnarok.fenrir.fragment.search.criteria.AudioSearchCriteria
import dev.ragnarok.fenrir.listener.EndlessRecyclerOnScrollListener
import dev.ragnarok.fenrir.listener.OnSectionResumeCallback
import dev.ragnarok.fenrir.listener.PicassoPauseOnScrollListener
import dev.ragnarok.fenrir.media.music.MusicPlaybackController.canPlayAfterCurrent
import dev.ragnarok.fenrir.media.music.MusicPlaybackController.currentAudio
import dev.ragnarok.fenrir.media.music.MusicPlaybackController.playAfterCurrent
import dev.ragnarok.fenrir.media.music.PlayerStatus
import dev.ragnarok.fenrir.modalbottomsheetdialogfragment.ModalBottomSheetDialogFragment
import dev.ragnarok.fenrir.modalbottomsheetdialogfragment.OptionRequest
import dev.ragnarok.fenrir.model.Audio
import dev.ragnarok.fenrir.model.AudioPlaylist
import dev.ragnarok.fenrir.model.menu.options.AudioOption
import dev.ragnarok.fenrir.nonNullNoEmpty
import dev.ragnarok.fenrir.orZero
import dev.ragnarok.fenrir.place.Place
import dev.ragnarok.fenrir.place.PlaceFactory.SearchByAudioPlace
import dev.ragnarok.fenrir.place.PlaceFactory.getArtistPlace
import dev.ragnarok.fenrir.place.PlaceFactory.getAudiosInAlbumPlace
import dev.ragnarok.fenrir.place.PlaceFactory.getPlayerPlace
import dev.ragnarok.fenrir.place.PlaceFactory.getSingleTabSearchPlace
import dev.ragnarok.fenrir.place.PlaceFactory.getSingleURLPhotoPlace
import dev.ragnarok.fenrir.settings.Settings
import dev.ragnarok.fenrir.util.AppPerms.hasReadWriteStoragePermission
import dev.ragnarok.fenrir.util.AppPerms.requestPermissionsAbs
import dev.ragnarok.fenrir.util.DownloadWorkUtils.doDownloadAudio
import dev.ragnarok.fenrir.util.HelperSimple
import dev.ragnarok.fenrir.util.HelperSimple.needHelp
import dev.ragnarok.fenrir.util.Mp3InfoHelper.getBitrate
import dev.ragnarok.fenrir.util.Utils
import dev.ragnarok.fenrir.util.ViewUtils.setupSwipeRefreshLayoutWithCurrentTheme
import dev.ragnarok.fenrir.util.toast.CustomSnackbars
import dev.ragnarok.fenrir.view.MySearchView
import dev.ragnarok.fenrir.view.navigation.AbsNavigationView
import kotlin.math.max

class AudiosFragment : BaseMvpFragment<AudiosPresenter, IAudiosView>(), IAudiosView,
    HorizontalPlaylistAdapter.Listener {
    private val requestWritePermission = requestPermissionsAbs(
        arrayOf(
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    ) {
        presenter?.continueDownload()
    }
    private var mSwipeRefreshLayout: SwipeRefreshLayout? = null
    private var mAudiosAdapter: AudiosAdapter? = null
    private var inTabsContainer = false
    private val simpleItemTouchCallback: ItemTouchHelper.SimpleCallback = object :
        ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            ItemTouchHelper.LEFT
        ) {
        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder
        ): Boolean {
            return presenter?.fireItemMoved(
                mAudiosAdapter?.getItemRawPosition(viewHolder.bindingAdapterPosition)
                    .orZero(),
                mAudiosAdapter?.getItemRawPosition(target.bindingAdapterPosition).orZero()
            ) == true
        }

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            when (actionState) {
                ItemTouchHelper.ACTION_STATE_DRAG if viewHolder != null -> {
                    presenter?.fireStoreMoveFromPosition(
                        mAudiosAdapter?.getItemRawPosition(
                            viewHolder.getBindingAdapterPosition()
                        )
                    )
                }

                ItemTouchHelper.ACTION_STATE_IDLE -> {
                    presenter?.fireDoFinalMove()
                }
            }
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, swipeDir: Int) {
            viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            mAudiosAdapter?.notifyItemChanged(viewHolder.bindingAdapterPosition)
            presenter?.firePlayAudio(
                requireActivity(),
                mAudiosAdapter?.getItemRawPosition(viewHolder.bindingAdapterPosition)
                    .orZero()
            )
        }

        override fun isItemViewSwipeEnabled(): Boolean {
            return !inTabsContainer
        }

        override fun isLongPressDragEnabled(): Boolean {
            return !Settings.get()
                .main().isUse_long_click_download && presenter?.isMyAudio == true && presenter?.isNotSearch == true
        }
    }
    private var isSelectMode = false
    private var isSaveMode = false
    private var headerPlaylist: View? = null
    private var mPlaylistAdapter: HorizontalPlaylistAdapter? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        inTabsContainer = requireArguments().getBoolean(Extra.IN_TABS_CONTAINER)
        isSelectMode = requireArguments().getBoolean(ACTION_SELECT)
        isSaveMode = false
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_music_main, container, false)
        val toolbar: Toolbar = root.findViewById(R.id.toolbar)
        val recyclerView: RecyclerView = root.findViewById(R.id.recycler_view)
        recyclerView.layoutManager = LinearLayoutManager(requireActivity())
        val goTo: FloatingActionButton = root.findViewById(R.id.goto_button)
        if (!inTabsContainer) {
            toolbar.visibility = View.VISIBLE
            (requireActivity() as AppCompatActivity).setSupportActionBar(toolbar)

            if (requireActivity() is MainActivity) {
                ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
                    val insets =
                        windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                    root.findViewById<View>(R.id.toolbar)?.setPadding(0, insets.top, 0, 0)
                    WindowInsetsCompat.CONSUMED
                }
            } else {
                ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
                    val insets =
                        windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                    val imeFixedBottom =
                        if (windowInsets.isVisible(WindowInsetsCompat.Type.ime())) max(
                            windowInsets.getInsets(
                                WindowInsetsCompat.Type.ime()
                            ).bottom, insets.bottom
                        ) else insets.bottom
                    root.findViewById<View>(R.id.actionbar)
                        ?.setPadding(insets.left, 0, insets.right, 0)
                    root.findViewById<View>(R.id.toolbar)
                        ?.setPadding(0, insets.top, 0, 0)
                    recyclerView.setPadding(insets.left, 0, insets.right, imeFixedBottom)
                    (goTo.layoutParams as? CoordinatorLayout.LayoutParams)?.bottomMargin =
                        imeFixedBottom + Utils.dp(16f)
                    (goTo.layoutParams as? CoordinatorLayout.LayoutParams)?.rightMargin =
                        insets.right + Utils.dp(16f)
                    WindowInsetsCompat.CONSUMED
                }
            }
        } else {
            toolbar.visibility = View.GONE
        }
        val searchView: MySearchView = root.findViewById(R.id.searchview)
        searchView.setRightButtonVisibility(false)
        searchView.setLeftIcon(R.drawable.magnify)
        searchView.setOnQueryTextListener(object : MySearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                lazyPresenter {
                    fireSearchRequestChanged(query)
                }
                return false
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                lazyPresenter {
                    fireSearchRequestChanged(newText)
                }
                return false
            }
        })
        mSwipeRefreshLayout = root.findViewById(R.id.refresh)
        mSwipeRefreshLayout?.setOnRefreshListener {
            presenter?.fireRefresh()
        }
        setupSwipeRefreshLayoutWithCurrentTheme(requireActivity(), mSwipeRefreshLayout)
        PicassoPauseOnScrollListener.addListener(recyclerView)
        recyclerView.addOnScrollListener(object : EndlessRecyclerOnScrollListener() {
            override fun onScrollToLastElement() {
                presenter?.fireScrollToEnd()
            }
        })
        ItemTouchHelper(simpleItemTouchCallback).attachToRecyclerView(recyclerView)
        val saveMode: FloatingActionButton = root.findViewById(R.id.save_mode_button)
        saveMode.visibility = when {
            isSelectMode -> View.GONE
            Settings.get()
                .main().isAudio_save_mode_button -> View.VISIBLE

            else -> View.GONE
        }
        saveMode.setOnClickListener {
            isSaveMode = !isSaveMode
            goTo.setImageResource(if (isSaveMode) R.drawable.check else R.drawable.audio_player)
            saveMode.setImageResource(if (isSaveMode) R.drawable.ic_dismiss else R.drawable.save)
            mAudiosAdapter?.toggleSelectMode(isSaveMode)
            presenter?.fireUpdateSelectMode()
        }
        if (isSelectMode) {
            goTo.setImageResource(R.drawable.check)
            saveMode.setImageResource(R.drawable.ic_dismiss)
        } else {
            goTo.setImageResource(R.drawable.audio_player)
            saveMode.setImageResource(R.drawable.save)
        }
        goTo.setOnLongClickListener {
            if (!isSelectMode && !isSaveMode) {
                val curr = currentAudio
                if (curr != null) {
                    getPlayerPlace(requireArguments().getLong(Extra.ACCOUNT_ID)).tryOpenWith(
                        requireActivity()
                    )
                } else {
                    customToast?.showToastError(R.string.null_audio)
                }
            } else {
                presenter?.fireSelectAll()
            }
            true
        }
        goTo.setOnClickListener {
            if (isSelectMode) {
                presenter?.fireSelectToSendAttachment()
            } else {
                if (isSaveMode) {
                    presenter?.fireMultipleDownload(requireActivity())
                    isSaveMode = false
                    goTo.setImageResource(R.drawable.audio_player)
                    saveMode.setImageResource(R.drawable.save)
                    mAudiosAdapter?.toggleSelectMode(isSaveMode)
                } else {
                    val curr = currentAudio
                    if (curr != null) {
                        val index =
                            presenter?.getAudioPos(curr) ?: -1
                        if (index >= 0) {
                            recyclerView.scrollToPosition(
                                index + mAudiosAdapter?.headersCount.orZero()
                            )
                        } else customToast?.showToast(R.string.audio_not_found)
                    } else customToast?.showToastError(R.string.null_audio)
                }
            }
        }
        val playlistId =
            if (requireArguments().containsKey(Extra.ALBUM_ID)) requireArguments().getInt(
                Extra.ALBUM_ID
            ) else null
        mAudiosAdapter = AudiosAdapter(
            data = mutableListOf(),
            notShowMy = playlistId == null && requireArguments().getLong(Extra.ACCOUNT_ID) == requireArguments().getLong(
                Extra.OWNER_ID
            ),
            iSSelectMode = isSelectMode
        )
        headerPlaylist = inflater.inflate(R.layout.header_audio_playlist, recyclerView, false)
        val headerPlaylistRecyclerView: RecyclerView? =
            headerPlaylist?.findViewById(R.id.header_audio_playlist)
        headerPlaylistRecyclerView?.layoutManager =
            LinearLayoutManager(requireActivity(), LinearLayoutManager.HORIZONTAL, false)
        mPlaylistAdapter = HorizontalPlaylistAdapter(mutableListOf())
        mPlaylistAdapter?.setListener(this)
        headerPlaylistRecyclerView?.adapter = mPlaylistAdapter
        mAudiosAdapter?.setClickListener(object : AudiosAdapter.ClickListener {
            override fun onClick(position: Int, audio: Audio) {
                presenter?.firePlayAudio(
                    requireActivity(),
                    position
                )
            }

            override fun onUrlPhotoOpen(url: String, prefix: String, photoPrefix: String) {
                getSingleURLPhotoPlace(url, prefix, photoPrefix).tryOpenWith(requireActivity())
            }

            override fun openMenu(position: Int, audio: Audio) {
                presenter?.fireOpenMenu(position, audio)
            }

            override fun onDownload(position: Int, audio: Audio) {
                presenter?.firePrepareDownload(position, audio)
            }
        })
        recyclerView.adapter = mAudiosAdapter
        return root
    }

    override fun updatePlaylists(playlist: MutableList<AudioPlaylist>) {
        mPlaylistAdapter?.setItems(playlist)
        mPlaylistAdapter?.notifyDataSetChanged()
        headerPlaylist?.let { mAudiosAdapter?.addHeader(it) }
    }

    private fun showSnackbar(@StringRes res: Int, isLong: Boolean) {
        CustomSnackbars.createCustomSnackbars(view)
            ?.setDurationSnack(if (isLong) BaseTransientBottomBar.LENGTH_LONG else BaseTransientBottomBar.LENGTH_SHORT)
            ?.defaultSnack(res, false)?.show()
    }

    override fun showAudioDeadHelper() {
        if (needHelp(HelperSimple.AUDIO_DEAD, 1)) {
            showSnackbar(R.string.audio_dead_helper, true)
        }
    }

    override fun onServiceBindEvent(@PlayerStatus status: Int) {
        mAudiosAdapter?.onServiceBindEvent(status)
    }

    override fun onDownloadAudioNextStage() {
        if (!hasReadWriteStoragePermission(requireActivity())) {
            requestWritePermission.launch()
            return
        }
        presenter?.continueDownload()
    }

    override fun onStartAudioDownload(
        accountId: Long,
        position: Int,
        audio: Audio
    ) {
        audio.downloadIndicator = 1
        notifyItemChanged(position)
        val ret = doDownloadAudio(
            requireActivity(),
            audio,
            accountId,
            Force = false,
            isLocal = false
        )
        when (ret) {
            0 -> customToast?.showToastBottom(R.string.saved_audio)

            1, 2 -> {
                CustomSnackbars.createCustomSnackbars(view)
                    ?.setDurationSnack(BaseTransientBottomBar.LENGTH_LONG)
                    ?.themedSnack(if (ret == 1) R.string.audio_force_download else R.string.audio_force_download_pc)
                    ?.setAction(
                        R.string.button_yes
                    ) {
                        doDownloadAudio(
                            requireActivity(),
                            audio,
                            accountId,
                            Force = true,
                            isLocal = false
                        )
                    }
                    ?.show()
            }

            else -> {
                audio.downloadIndicator = 0
                notifyItemChanged(position)
                customToast?.showToastError(R.string.error_audio)
            }
        }
    }

    override fun onShowBitrate(duration: Int, size: Long) {
        CustomSnackbars.createCustomSnackbars(view)
            ?.setDurationSnack(BaseTransientBottomBar.LENGTH_LONG)
            ?.themedSnack(getBitrate(requireActivity(), duration, size))
            ?.show()
    }

    override fun onSharePlaylist(
        accountId: Long,
        playlist: AudioPlaylist
    ) {
        startForSendAttachments(requireActivity(), accountId, playlist)
    }

    override fun onSelectToSendAttachment(audios: ArrayList<Audio>) {
        val intent = Intent()
        intent.putParcelableArrayListExtra(
            Extra.ATTACHMENTS, audios
        )
        requireActivity().setResult(Activity.RESULT_OK, intent)
        requireActivity().finish()
    }

    override fun onOpenMenu(accountId: Long, position: Int, audio: Audio, playlistId: Int?) {
        val menus = ModalBottomSheetDialogFragment.Builder()
            .add(
                OptionRequest(
                    AudioOption.play_item_audio,
                    getString(R.string.play),
                    R.drawable.play,
                    true
                )
            )
        if (canPlayAfterCurrent()) {
            menus.add(
                OptionRequest(
                    AudioOption.play_item_after_current_audio,
                    getString(R.string.play_audio_after_current),
                    R.drawable.play_next,
                    false
                )
            )
        }
        if (audio.ownerId != accountId) {
            menus.add(
                OptionRequest(
                    AudioOption.add_item_audio,
                    getString(R.string.action_add),
                    R.drawable.list_add,
                    true
                )
            )
                .add(
                    OptionRequest(
                        AudioOption.add_and_download_button,
                        getString(R.string.add_and_download_button),
                        R.drawable.add_download,
                        false
                    )
                )
        } else {
            if (playlistId.orZero() == 0) {
                menus.add(
                    OptionRequest(
                        AudioOption.add_item_audio,
                        getString(R.string.delete),
                        R.drawable.ic_outline_delete,
                        true
                    )
                )
            } else {
                menus.add(
                    OptionRequest(
                        AudioOption.add_item_audio,
                        getString(R.string.delete_from_playlist),
                        R.drawable.ic_outline_delete,
                        false
                    )
                )
            }
            menus.add(
                OptionRequest(
                    AudioOption.edit_track,
                    getString(R.string.edit),
                    R.drawable.about_writed,
                    true
                )
            )
        }
        menus.add(
            OptionRequest(
                AudioOption.share_button,
                getString(R.string.share),
                R.drawable.ic_outline_share,
                true
            )
        )
            .add(
                OptionRequest(
                    AudioOption.save_item_audio,
                    getString(R.string.save),
                    R.drawable.save,
                    true
                )
            )
        if (audio.albumId != 0) menus.add(
            OptionRequest(
                AudioOption.open_album,
                getString(R.string.open_album),
                R.drawable.audio_album,
                false
            )
        )
        menus.add(
            OptionRequest(
                AudioOption.get_recommendation_by_audio,
                getString(R.string.get_recommendation_by_audio),
                R.drawable.music_mic,
                false
            )
        )
        if (audio.main_artists.nonNullNoEmpty()) menus.add(
            OptionRequest(
                AudioOption.goto_artist,
                getString(R.string.audio_goto_artist),
                R.drawable.artist_icon,
                false
            )
        )
        menus.add(
            OptionRequest(
                AudioOption.get_lyrics_menu,
                getString(R.string.get_lyrics_menu),
                R.drawable.lyric,
                false
            )
        )
            .add(
                OptionRequest(
                    AudioOption.bitrate_item_audio,
                    getString(R.string.get_bitrate),
                    R.drawable.high_quality,
                    false
                )
            )
            .add(
                OptionRequest(
                    AudioOption.search_by_artist,
                    getString(R.string.search_by_artist),
                    R.drawable.magnify,
                    true
                )
            )
            .add(
                OptionRequest(
                    AudioOption.copy_url,
                    getString(R.string.copy_url),
                    R.drawable.content_copy,
                    false
                )
            )
            .header(
                Utils.firstNonEmptyString(audio.artist, " ") + " - " + audio.title,
                R.drawable.song,
                audio.thumb_image_little
            )
            .columns(2)
            .show(
                childFragmentManager,
                "audio_options"
            ) { _, option ->
                when (option.id) {
                    AudioOption.play_item_audio -> {
                        presenter?.firePlayAudio(
                            requireActivity(),
                            position
                        )
                    }

                    AudioOption.play_item_after_current_audio -> playAfterCurrent(
                        audio
                    )

                    AudioOption.edit_track -> {
                        val root = View.inflate(requireActivity(), R.layout.entry_audio_info, null)
                        root.findViewById<TextInputEditText>(R.id.edit_artist).setText(audio.artist)
                        root.findViewById<TextInputEditText>(R.id.edit_title).setText(audio.title)
                        MaterialAlertDialogBuilder(requireActivity())
                            .setTitle(R.string.enter_audio_info)
                            .setCancelable(true)
                            .setView(root)
                            .setPositiveButton(R.string.button_ok) { _, _ ->
                                presenter?.fireEditTrack(
                                    position,
                                    root.findViewById<TextInputEditText>(R.id.edit_artist).text?.trim()
                                        .toString(),
                                    root.findViewById<TextInputEditText>(R.id.edit_title).text?.trim()
                                        .toString(),
                                    audio
                                )
                            }
                            .setNegativeButton(R.string.button_cancel, null)
                            .show()
                    }

                    AudioOption.share_button -> startForSendAttachments(
                        requireActivity(),
                        accountId,
                        audio
                    )

                    AudioOption.search_by_artist -> getSingleTabSearchPlace(
                        accountId,
                        SearchContentType.AUDIOS,
                        AudioSearchCriteria(
                            audio.artist, by_artist = true, in_main_page = false
                        )
                    ).tryOpenWith(requireActivity())

                    AudioOption.get_lyrics_menu -> presenter?.fireGetLyrics(audio)
                    AudioOption.get_recommendation_by_audio -> SearchByAudioPlace(
                        accountId, audio.ownerId, audio.id
                    ).tryOpenWith(requireActivity())

                    AudioOption.open_album -> getAudiosInAlbumPlace(
                        accountId,
                        audio.album_owner_id,
                        audio.albumId,
                        audio.album_access_key
                    ).tryOpenWith(requireActivity())

                    AudioOption.copy_url -> {
                        val clipboard =
                            requireActivity().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager?
                        val clip = ClipData.newPlainText("response", audio.url)
                        clipboard?.setPrimaryClip(clip)
                        customToast?.showToast(R.string.copied)
                    }

                    AudioOption.add_item_audio -> {
                        val myAudio = audio.ownerId == accountId
                        if (myAudio) {
                            presenter?.fireDelete(position, audio)
                        } else {
                            presenter?.fireAddTrack(audio)
                        }
                    }

                    AudioOption.add_and_download_button -> {
                        if (audio.ownerId != accountId) {
                            presenter?.fireAddTrack(audio)
                        }
                        presenter?.firePrepareDownload(position, audio)
                    }

                    AudioOption.save_item_audio -> {
                        presenter?.firePrepareDownload(position, audio)
                    }

                    AudioOption.bitrate_item_audio -> presenter?.fireGetBitrate(audio)

                    AudioOption.goto_artist -> {
                        val artists = Utils.getArrayFromHash(
                            audio.main_artists
                        )
                        if (audio.main_artists?.keys?.size.orZero() > 1) {
                            MaterialAlertDialogBuilder(requireActivity())
                                .setItems(artists[1]) { _, which ->
                                    getArtistPlace(
                                        accountId,
                                        artists[0][which]
                                    ).tryOpenWith(requireActivity())
                                }
                                .show()
                        } else {
                            getArtistPlace(
                                accountId,
                                artists[0][0]
                            ).tryOpenWith(requireActivity())
                        }
                    }
                }
            }
    }

    override fun onAudioLyricsReceived(lyricText: String, audio: Audio) {
        val title = audio.artistAndTitle
        MaterialAlertDialogBuilder(requireActivity())
            .setIcon(R.drawable.dir_song)
            .setMessage(lyricText)
            .setTitle(title)
            .setPositiveButton(R.string.button_ok, null)
            .setNeutralButton(R.string.copy_text) { _, _ ->
                val clipboard = requireActivity().getSystemService(
                    Context.CLIPBOARD_SERVICE
                ) as ClipboardManager?
                val clip = ClipData.newPlainText("response", lyricText)
                clipboard?.setPrimaryClip(clip)
                customToast?.showToast(R.string.copied_to_clipboard)
            }
            .setCancelable(true)
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (!inTabsContainer) {
            Settings.get().ui().notifyPlaceResumed(Place.AUDIOS)
            val actionBar = supportToolbarFor(this)
            if (actionBar != null) {
                actionBar.setTitle(R.string.music)
                actionBar.subtitle = null
            }
            if (requireActivity() is OnSectionResumeCallback) {
                (requireActivity() as OnSectionResumeCallback).onSectionResume(AbsNavigationView.SECTION_ITEM_AUDIOS)
            }
            ActivityFeatures.Builder()
                .begin()
                .setHideNavigationMenu(false)
                .build()
                .apply(requireActivity())
        }
    }

    override fun getPresenterFactory(saveInstanceState: Bundle?): AudiosPresenter {
        val accessKey =
            if (requireArguments().containsKey(Extra.ACCESS_KEY)) requireArguments().getString(
                Extra.ACCESS_KEY
            ) else null
        val albumId = if (requireArguments().containsKey(Extra.ALBUM_ID)) requireArguments().getInt(
            Extra.ALBUM_ID
        ) else null
        return AudiosPresenter(
            requireArguments().getLong(Extra.ACCOUNT_ID),
            requireArguments().getLong(Extra.OWNER_ID),
            albumId,
            accessKey,
            requireArguments().getBoolean(ACTION_SELECT),
            saveInstanceState
        )
    }

    override fun displayList(audios: MutableList<Audio>) {
        mAudiosAdapter?.setItems(audios)
    }

    override fun notifyListChanged() {
        mAudiosAdapter?.notifyDataSetChanged()
    }

    override fun notifyItemMoved(fromPosition: Int, toPosition: Int) {
        mAudiosAdapter?.notifyItemBindableMoved(fromPosition, toPosition)
    }

    override fun notifyItemRemoved(index: Int) {
        mAudiosAdapter?.notifyItemBindableRemoved(index)
    }

    override fun notifyItemChanged(index: Int) {
        mAudiosAdapter?.notifyItemBindableChanged(index)
    }

    override fun notifyDataAdded(position: Int, count: Int) {
        mAudiosAdapter?.notifyItemBindableRangeInserted(position, count)
    }

    override fun displayRefreshing(refreshing: Boolean) {
        mSwipeRefreshLayout?.isRefreshing = refreshing
    }

    override fun onPlayListClick(item: AudioPlaylist, pos: Int) {
        if (item.owner_id == Settings.get()
                .accounts().current
        ) presenter?.onDelete(item) else presenter?.onAdd(item)
    }

    override fun onShareClick(item: AudioPlaylist, pos: Int) {
        presenter?.fireSharePlaylistClick(item)
    }

    companion object {
        const val ACTION_SELECT = "AudiosFragment.ACTION_SELECT"
        fun buildArgs(accountId: Long, ownerId: Long, albumId: Int?, access_key: String?): Bundle {
            val args = Bundle()
            args.putLong(Extra.OWNER_ID, ownerId)
            args.putLong(Extra.ACCOUNT_ID, accountId)
            if (albumId != null) {
                args.putInt(Extra.ALBUM_ID, albumId)
            }
            if (access_key.nonNullNoEmpty()) {
                args.putString(Extra.ACCESS_KEY, access_key)
            }
            return args
        }

        fun newInstance(args: Bundle): AudiosFragment {
            val fragment = AudiosFragment()
            fragment.arguments = args
            return fragment
        }

        fun newInstance(args: Bundle, isSelect: Boolean): AudiosFragment {
            args.putBoolean(ACTION_SELECT, isSelect)
            val fragment = AudiosFragment()
            fragment.arguments = args
            return fragment
        }
    }
}