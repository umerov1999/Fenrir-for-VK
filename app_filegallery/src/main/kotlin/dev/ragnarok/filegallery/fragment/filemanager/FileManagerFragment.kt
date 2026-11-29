package dev.ragnarok.filegallery.fragment.filemanager

import android.animation.Animator
import android.animation.ObjectAnimator
import android.app.Activity.RESULT_OK
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Parcelable
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.net.toFile
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import dev.ragnarok.filegallery.Extra
import dev.ragnarok.filegallery.R
import dev.ragnarok.filegallery.StubAnimatorListener
import dev.ragnarok.filegallery.activity.EnterPinActivity
import dev.ragnarok.filegallery.filePathToUrl
import dev.ragnarok.filegallery.fragment.base.BaseMvpFragment
import dev.ragnarok.filegallery.fragment.filemanager.FileManagerAdapter.ClickListener
import dev.ragnarok.filegallery.fragment.tagowner.TagOwnerBottomSheet
import dev.ragnarok.filegallery.fragment.tagowner.TagOwnerBottomSheet.Companion.REQUEST_TAG
import dev.ragnarok.filegallery.getParcelableCompat
import dev.ragnarok.filegallery.getParcelableExtraCompat
import dev.ragnarok.filegallery.listener.BackPressCallback
import dev.ragnarok.filegallery.listener.CanBackPressedCallback
import dev.ragnarok.filegallery.listener.OnSectionResumeCallback
import dev.ragnarok.filegallery.listener.PicassoPauseOnScrollListener
import dev.ragnarok.filegallery.listener.UpdatableNavigation
import dev.ragnarok.filegallery.media.music.MusicPlaybackController
import dev.ragnarok.filegallery.media.music.MusicPlaybackService
import dev.ragnarok.filegallery.media.music.PlayerStatus
import dev.ragnarok.filegallery.modalbottomsheetdialogfragment.ModalBottomSheetDialogFragment
import dev.ragnarok.filegallery.modalbottomsheetdialogfragment.OptionRequest
import dev.ragnarok.filegallery.model.Audio
import dev.ragnarok.filegallery.model.FileItem
import dev.ragnarok.filegallery.model.FileType
import dev.ragnarok.filegallery.model.SectionItem
import dev.ragnarok.filegallery.model.Video
import dev.ragnarok.filegallery.model.menu.options.FileManagerOption
import dev.ragnarok.filegallery.nonNullNoEmpty
import dev.ragnarok.filegallery.place.PlaceFactory
import dev.ragnarok.filegallery.place.PlaceFactory.getPhotoLocalPlace
import dev.ragnarok.filegallery.place.PlaceFactory.getPlayerPlace
import dev.ragnarok.filegallery.settings.CurrentTheme
import dev.ragnarok.filegallery.settings.Settings
import dev.ragnarok.filegallery.upload.Upload
import dev.ragnarok.filegallery.util.FileUtil
import dev.ragnarok.filegallery.util.Utils
import dev.ragnarok.filegallery.util.ViewUtils
import dev.ragnarok.filegallery.util.coroutines.CancelableJob
import dev.ragnarok.filegallery.util.coroutines.CoroutinesUtils.delayTaskFlow
import dev.ragnarok.filegallery.util.coroutines.CoroutinesUtils.toMain
import dev.ragnarok.filegallery.util.toast.CustomSnackbars
import dev.ragnarok.filegallery.view.MySearchView
import dev.ragnarok.filegallery.view.natives.animation.ThorVGLottieView
import java.io.File
import java.lang.reflect.Method

class FileManagerFragment : BaseMvpFragment<FileManagerPresenter, IFileManagerView>(),
    IFileManagerView, ClickListener, BackPressCallback, CanBackPressedCallback,
    DocsUploadAdapter.ActionListener {
    private var mRecyclerView: RecyclerView? = null
    private var mLayoutManager: GridLayoutManager? = null
    private var empty: TextView? = null
    private var loading: ThorVGLottieView? = null
    private var tvCurrentDir: TextView? = null
    private var mAdapter: FileManagerAdapter? = null
    private var mSwipeRefreshLayout: SwipeRefreshLayout? = null
    private var mSelected: FloatingActionButton? = null

    private var animationDispose = CancelableJob()
    private var mAnimationLoaded = false
    private var animLoad: ObjectAnimator? = null
    private var mySearchView: MySearchView? = null
    private var musicButton: FloatingActionButton? = null

    private var mUploadAdapter: DocsUploadAdapter? = null
    private var mUploadRoot: View? = null
    private var appBarView: AppBarLayout? = null
    private var appVerticalOffset = 0

    private val requestPhotoUpdate = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null && (result.data
                ?: return@registerForActivityResult)
                .extras != null
        ) {
            lazyPresenter {
                scrollTo(
                    ((result.data ?: return@lazyPresenter).extras
                        ?: return@lazyPresenter).getString(Extra.PATH) ?: return@lazyPresenter
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        animationDispose.cancel()
    }

    override fun onResume() {
        super.onResume()
        if (requireActivity() is OnSectionResumeCallback) {
            (requireActivity() as OnSectionResumeCallback).onSectionResume(SectionItem.FILE_MANAGER)
        }
    }

    override fun getPresenterFactory(saveInstanceState: Bundle?) = FileManagerPresenter(
        File(requireArguments().getString(Extra.PATH)!!),
        requireArguments().getBoolean(Extra.POSITION)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        parentFragmentManager.setFragmentResultListener(
            TagOwnerBottomSheet.SELECTED_OWNER_KEY, this
        ) { _, result ->
            presenter?.setSelectedOwner(
                result.getParcelableCompat(Extra.NAME) ?: return@setFragmentResultListener
            )
        }
    }

    @Throws(ReflectiveOperationException::class)
    internal fun getReflectedMethod(
        declaringClass: Class<*>,
        methodName: String,
        vararg parameterTypes: Class<*>
    ) = declaringClass.getDeclaredMethod(methodName, *parameterTypes)
        .also { it.isAccessible = true }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root = inflater.inflate(R.layout.fragment_file_explorer, container, false)
        (requireActivity() as AppCompatActivity).setSupportActionBar(root.findViewById(R.id.toolbar))

        appBarView = root.findViewById(R.id.actionbar)
        appBarView?.addOnOffsetChangedListener { _, i ->
            appVerticalOffset = i
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
            val insets =
                windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.findViewById<View>(R.id.toolbar)?.setPadding(0, insets.top, 0, 0)
            WindowInsetsCompat.CONSUMED
        }

        mRecyclerView = root.findViewById(R.id.list)
        empty = root.findViewById(R.id.empty)
        mySearchView = root.findViewById(R.id.searchview)
        mySearchView?.setRightButtonVisibility(true)
        mySearchView?.setRightIcon(R.drawable.ic_favorite_add)
        mySearchView?.setLeftIcon(R.drawable.magnify)
        mySearchView?.setOnBackButtonClickListener(object : MySearchView.OnBackButtonClickListener {
            override fun onBackButtonClick() {
                presenter?.doSearch(mySearchView?.text?.toString(), true)
            }
        })

        mySearchView?.setOnAdditionalButtonClickListener(object :
            MySearchView.OnAdditionalButtonClickListener {
            override fun onAdditionalButtonClick() {
                TagOwnerBottomSheet.createSelectMode().show(parentFragmentManager, "selectOwner")
            }
        })

        mySearchView?.setOnQueryTextListener(object : MySearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                presenter?.doSearch(query, true)
                return false
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                presenter?.doSearch(newText, false)
                return false
            }
        })

        val uploadRecyclerView: RecyclerView = root.findViewById(R.id.uploads_recycler_view)
        uploadRecyclerView.layoutManager =
            LinearLayoutManager(requireActivity(), LinearLayoutManager.HORIZONTAL, false)
        mUploadAdapter = DocsUploadAdapter(emptyList(), this)
        uploadRecyclerView.adapter = mUploadAdapter
        mUploadRoot = root.findViewById(R.id.uploads_root)

        val columns = resources.getInteger(R.integer.files_column_count)
        mLayoutManager = GridLayoutManager(requireActivity(), columns, RecyclerView.VERTICAL, false)
        mRecyclerView?.layoutManager = mLayoutManager
        PicassoPauseOnScrollListener.addListener(mRecyclerView)
        tvCurrentDir = root.findViewById(R.id.current_path)
        loading = root.findViewById(R.id.loading)

        tvCurrentDir?.setOnClickListener {
            var getPathMethod: Method? = null
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R) {
                getPathMethod = getReflectedMethod(StorageVolume::class.java, "getPathFile")
            }

            val menus = ModalBottomSheetDialogFragment.Builder()
                .header(
                    getString(R.string.select_storage),
                    R.drawable.check, null
                )
                .columns(1)

            val storageManager =
                requireActivity().getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            var s = 0
            for (i in storageManager?.storageVolumes.orEmpty()) {
                if (i.state != Environment.MEDIA_MOUNTED) {
                    continue
                }
                val path = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    (getPathMethod?.invoke(i) as? File)?.absolutePath
                } else {
                    i.directory?.absolutePath
                }
                if (path.isNullOrEmpty()) {
                    continue
                }
                menus.add(
                    OptionRequest(
                        s++,
                        path,
                        R.drawable.dir_icon,
                        true
                    )
                )
            }
            menus.show(
                childFragmentManager,
                "select_storage"
            ) { _, option ->
                option.title.nonNullNoEmpty {
                    val s = File(it)
                    if (s.exists() && s.canRead()) {
                        presenter?.setCurrent(s)
                    }
                }
            }
        }

        animLoad = ObjectAnimator.ofFloat(loading, View.ALPHA, 0.0f).setDuration(1000)
        animLoad?.addListener(object : StubAnimatorListener() {
            override fun onAnimationEnd(animation: Animator) {
                loading?.releaseAnimation()
                loading?.visibility = View.GONE
                loading?.alpha = 1f
            }

            override fun onAnimationCancel(animation: Animator) {
                loading?.releaseAnimation()
                loading?.visibility = View.GONE
                loading?.alpha = 1f
            }
        })

        mSwipeRefreshLayout = root.findViewById(R.id.swipeRefreshLayout)
        mSwipeRefreshLayout?.setOnRefreshListener {
            mSwipeRefreshLayout?.isRefreshing = false
            if (presenter?.canRefresh() == true) {
                presenter?.loadFiles(
                    back = false, caches = false,
                    fromCache = false
                )
            }
        }
        ViewUtils.setupSwipeRefreshLayoutWithCurrentTheme(requireActivity(), mSwipeRefreshLayout)
        mAdapter = FileManagerAdapter(requireActivity(), emptyList())
        mAdapter?.setClickListener(this)
        mRecyclerView?.adapter = mAdapter

        musicButton = root.findViewById(R.id.music_button)
        mSelected = root.findViewById(R.id.selected_button)
        mSelected?.setOnClickListener {
            presenter?.setSelectedOwner(null)
        }

        musicButton?.setOnLongClickListener {
            val curr = MusicPlaybackController.currentAudio
            if (curr != null) {
                getPlayerPlace().tryOpenWith(requireActivity())
            } else customToast
                ?.showToastError(R.string.null_audio)
            false
        }
        musicButton?.setOnClickListener {
            val curr = MusicPlaybackController.currentAudio
            if (curr != null && curr.isLocal) {
                if (presenter?.scrollTo(
                        curr.url?.toUri()?.toFile()?.absolutePath.toString()
                    ) != true
                ) {
                    customToast?.showToastError(R.string.audio_not_found)
                }
            } else customToast?.showToastError(R.string.null_audio)
        }
        return root
    }

    override fun onBusy(path: String) {
        PlaceFactory.getFileManagerPlace(
            path,
            true,
            arguments?.getBoolean(Extra.SELECT) == true
        )
            .tryOpenWith(requireActivity())
    }

    override fun onClick(position: Int, item: FileItem) {
        if (item.type == FileType.folder) {
            val sel = File(item.file_path ?: return)
            if (presenter?.canRefresh() == true) {
                mLayoutManager?.onSaveInstanceState()
                    ?.let { presenter?.backupDirectoryScroll(it, appVerticalOffset) }
                presenter?.setCurrent(sel)
            } else {
                PlaceFactory.getFileManagerPlace(
                    sel.absolutePath,
                    true,
                    arguments?.getBoolean(Extra.SELECT) == true
                )
                    .tryOpenWith(requireActivity())
            }
            return
        } else {
            if (arguments?.getBoolean(Extra.SELECT) == true) {
                requireActivity().setResult(
                    RESULT_OK,
                    Intent().setData(Uri.fromFile(item.file_path?.let {
                        File(
                            it
                        )
                    }))
                )
                requireActivity().finish()
            } else {
                presenter?.onClickFile(item)
            }
        }
    }

    private fun onUpdateTimeFile(item: FileItem) {
        val tmp = File(item.file_path ?: return)
        if (tmp.setLastModified(System.currentTimeMillis())) {
            showMessage(R.string.success)
            presenter?.loadFiles(
                back = false, caches = false,
                fromCache = false
            )
        }
    }

    private fun onDirTag(item: FileItem) {
        if (item.isHasTag) {
            MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.attention)
                .setMessage(getString(R.string.do_tag_remove, item.file_name))
                .setPositiveButton(R.string.button_yes) { _, _ ->
                    presenter?.fireRemoveDirTag(item)
                }
                .setNegativeButton(R.string.button_cancel, null)
                .show()
        } else {
            TagOwnerBottomSheet.create(item)
                .show(parentFragmentManager, "tag_add")
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        parentFragmentManager.setFragmentResultListener(
            REQUEST_TAG,
            this
        ) { _, result ->
            if (result.containsKey(Extra.PATH)) {
                result.getParcelableCompat<FileItem>(Extra.PATH)
                    ?.let { presenter?.onAddTagFromDialog(it) }
            }
        }
    }

    override fun onToggleDirTag(item: FileItem) {
        presenter?.fireToggleDirTag(item)
    }

    private val requestEnterPin = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.getParcelableExtraCompat<FileItem>(Extra.PATH)
                ?.let { presenter?.fireDelete(it) }
        }
    }

    private fun startEnterPinActivity(item: FileItem) {
        requestEnterPin.launch(
            EnterPinActivity.getIntent(requireActivity()).putExtra(Extra.PATH, item)
        )
    }

    private fun onDelete(item: FileItem) {
        if (Settings.get().main().isDeleteDisabled) {
            showMessage(R.string.delete_disabled)
            return
        }
        MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.attention)
            .setMessage(getString(R.string.do_remove, item.file_name))
            .setPositiveButton(R.string.button_yes) { _, _ ->
                if (Settings.get().security().isUsePinForEntrance && Settings.get().security()
                        .hasPinHash
                ) {
                    startEnterPinActivity(item)
                } else {
                    presenter?.fireDelete(item)
                }
            }
            .setNegativeButton(R.string.button_cancel, null)
            .show()
    }

    private fun onRemotePlay(audio: FileItem) {
        audio.file_path?.let {
            presenter?.fireFileForRemotePlaySelected(
                it
            )
        }
    }

    override fun onBackPressed(): Boolean {
        if (presenter?.canLoadUp() == true) {
            mLayoutManager?.onSaveInstanceState()
                ?.let { presenter?.backupDirectoryScroll(it, appVerticalOffset) }
            presenter?.loadUp()
            mySearchView?.clear()
            return false
        }
        return true
    }

    companion object {
        fun buildArgs(path: String, base: Boolean, isSelect: Boolean): Bundle {
            val args = Bundle()
            args.putString(Extra.PATH, path)
            args.putBoolean(Extra.POSITION, base)
            args.putBoolean(Extra.SELECT, isSelect)
            return args
        }

        fun newInstance(args: Bundle): FileManagerFragment {
            val fragment = FileManagerFragment()
            fragment.arguments = args
            return fragment
        }

        fun isExtension(str: String, ext: Set<String>): Boolean {
            var ret = false
            for (i in ext) {
                if (str.endsWith(i, true)) {
                    ret = true
                    break
                }
            }
            return ret
        }
    }

    override fun displayData(items: ArrayList<FileItem>) {
        mAdapter?.setItems(items)
    }

    override fun resolveEmptyText(visible: Boolean) {
        empty?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    override fun resolveLoading(visible: Boolean) {
        animationDispose.cancel()
        if (mAnimationLoaded && !visible) {
            mAnimationLoaded = false
            animLoad?.start()
        } else if (!mAnimationLoaded && visible) {
            animLoad?.end()
            animationDispose.set(delayTaskFlow(300).toMain {
                mAnimationLoaded = true
                loading?.visibility = View.VISIBLE
                loading?.alpha = 1f
                loading?.fromRes(
                    R.raw.s_loading,
                    intArrayOf(
                        0x333333,
                        CurrentTheme.getColorPrimary(activity),
                        0x777777,
                        CurrentTheme.getColorSecondary(activity)
                    )
                )
                loading?.startAnimation()
            })
        }
    }

    override fun showMessage(@StringRes res: Int) {
        customToast?.setAnchorView(mRecyclerView)?.setDuration(Toast.LENGTH_LONG)?.showToast(res)
    }

    override fun updateSelectedMode(show: Boolean) {
        mSelected?.visibility = if (show) View.VISIBLE else View.GONE
        mAdapter?.updateSelectedMode(show)
    }

    override fun notifyAllChanged() {
        musicButton?.show()
        mAdapter?.notifyDataSetChanged()
    }

    override fun updatePathString(file: String) {
        tvCurrentDir?.text = file
        if (requireActivity() is UpdatableNavigation) {
            (requireActivity() as UpdatableNavigation).onUpdateNavigation()
        }
    }

    override fun restoreScroll(scroll: Parcelable, appVerticalOffset: Int) {
        mLayoutManager?.onRestoreInstanceState(scroll)
        val layoutParams = appBarView?.layoutParams as? CoordinatorLayout.LayoutParams
        val behavior = layoutParams?.behavior as? AppBarLayout.Behavior
        behavior?.setTopAndBottomOffset(
            appVerticalOffset
        )
    }

    override fun displayGalleryUnSafe(parcelNativePointer: Long, position: Int, reversed: Boolean) {
        getPhotoLocalPlace(parcelNativePointer, position, reversed).setActivityResultLauncher(
            requestPhotoUpdate
        ).tryOpenWith(requireActivity())
    }

    override fun displayVideo(video: Video) {
        PlaceFactory.getInternalPlayerPlace(video).tryOpenWith(requireActivity())
    }

    override fun startPlayAudios(audios: ArrayList<Audio>, position: Int) {
        MusicPlaybackService.startForPlayList(requireActivity(), audios, position)
        if (!Settings.get().main().isShow_mini_player)
            getPlayerPlace().tryOpenWith(requireActivity())
    }

    override fun onScrollTo(pos: Int) {
        mLayoutManager?.scrollToPosition(pos)
    }

    override fun notifyItemChanged(pos: Int) {
        mAdapter?.notifyItemChanged(pos)
    }

    override fun canBackPressed(): Boolean {
        return presenter?.canLoadUp() == true
    }

    override fun onRemoveClick(upload: Upload) {
        presenter?.fireRemoveClick(
            upload
        )
    }

    override fun setUploadDataVisible(visible: Boolean) {
        mUploadRoot?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    override fun displayUploads(data: List<Upload>) {
        mUploadAdapter?.setData(data)
    }

    override fun notifyUploadItemsAdded(position: Int, count: Int) {
        mUploadAdapter?.notifyItemRangeInserted(position, count)
    }

    override fun notifyUploadItemChanged(position: Int) {
        mUploadAdapter?.notifyItemChanged(position)
    }

    override fun notifyUploadItemRemoved(position: Int) {
        mUploadAdapter?.notifyItemRemoved(position)
    }

    override fun notifyUploadProgressChanged(position: Int, progress: Int, smoothly: Boolean) {
        mUploadAdapter?.changeUploadProgress(position, progress, smoothly)
    }

    override fun onShowBitrate(bitrate: Int, size: Long) {
        CustomSnackbars.createCustomSnackbars(view)
            ?.setDurationSnack(Snackbar.LENGTH_LONG)
            ?.themedSnack(
                getString(
                    R.string.bitrate,
                    bitrate,
                    Utils.BytesToSize(size)
                )
            )
            ?.show()
    }

    override fun onOpenAudioMenu(position: Int, item: FileItem) {
        val t = Audio()
        t.setId(item.fileNameHash)
        t.setOwnerId(item.filePathHash)
        t.setUrl(item.file_path?.filePathToUrl())
        t.setThumb_image(item.file_path?.filePathToUrl("thumb_file"))
        t.setDuration(item.size.toInt())

        var trackName: String = item.file_name?.replace(".mp3", "") ?: ""
        val artist: String
        val arr = trackName.split(Regex(" - ")).toTypedArray()
        if (arr.size > 1) {
            artist = arr[0]
            trackName = trackName.replace("$artist - ", "")
        } else {
            artist = item.parent_name ?: ""
        }
        t.setIsLocal()
        t.setArtist(artist)
        t.setTitle(trackName)
        val menus = ModalBottomSheetDialogFragment.Builder()
            .add(
                OptionRequest(
                    FileManagerOption.play_item_audio,
                    getString(R.string.play),
                    R.drawable.play,
                    true
                )
            )
        if (MusicPlaybackController.canPlayAfterCurrent()) {
            menus.add(
                OptionRequest(
                    FileManagerOption.play_item_after_current_audio,
                    getString(R.string.play_audio_after_current),
                    R.drawable.play_next,
                    false
                )
            )
        }
        menus.add(
            OptionRequest(
                FileManagerOption.bitrate_item_audio,
                getString(R.string.get_bitrate),
                R.drawable.high_quality,
                false
            )
        )
            .add(
                OptionRequest(
                    FileManagerOption.open_with_item,
                    getString(R.string.open_with),
                    R.drawable.ic_external,
                    false
                )
            )
            .add(
                OptionRequest(
                    FileManagerOption.share_item,
                    getString(R.string.share),
                    R.drawable.ic_share,
                    false
                )
            )
            .add(
                OptionRequest(
                    FileManagerOption.update_file_time_item,
                    getString(R.string.update_time),
                    R.drawable.ic_recent,
                    false
                )
            )
        if (Settings.get().main().localServer.enabled) {
            menus.add(
                OptionRequest(
                    FileManagerOption.play_via_local_server,
                    getString(R.string.play_remote),
                    R.drawable.remote_cloud,
                    false
                )
            )
        }
        menus.add(
            OptionRequest(
                FileManagerOption.add_dir_tag_item,
                if (item.isHasTag) getString(R.string.remove_dir_tag) else getString(
                    R.string.add_dir_tag
                ),
                R.drawable.star,
                false
            )
        )
            .add(
                OptionRequest(
                    FileManagerOption.delete_item,
                    getString(R.string.delete),
                    R.drawable.ic_outline_delete,
                    false
                )
            )
            .header(
                item.file_name,
                R.drawable.song,
                t.thumb_image
            )
            .columns(2)
            .show(
                childFragmentManager,
                "audio_options", { _, option ->
                    notifyItemChanged(position)
                    when (option.id) {
                        FileManagerOption.play_via_local_server -> {
                            onRemotePlay(item)
                        }

                        FileManagerOption.add_dir_tag_item -> {
                            onDirTag(item)
                        }

                        FileManagerOption.delete_item -> {
                            onDelete(item)
                        }

                        FileManagerOption.play_item_audio -> {
                            onClick(position, item)
                        }

                        FileManagerOption.play_item_after_current_audio -> MusicPlaybackController.playAfterCurrent(
                            t
                        )

                        FileManagerOption.bitrate_item_audio -> presenter?.fireGetLocalBitrate(t)
                        FileManagerOption.open_with_item -> {
                            val intentOpen = Intent(Intent.ACTION_VIEW)
                            intentOpen.setDataAndType(
                                FileUtil.getExportedUriForFile(
                                    requireActivity(),
                                    File(item.file_path ?: return@show)
                                ), MimeTypeMap.getSingleton()
                                    .getMimeTypeFromExtension(File(item.file_path).extension)
                            )
                            intentOpen.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            startActivity(intentOpen)
                        }

                        FileManagerOption.share_item -> {
                            val intentSend = Intent(Intent.ACTION_SEND)
                            intentSend.type = MimeTypeMap.getSingleton()
                                .getMimeTypeFromExtension(
                                    File(
                                        item.file_path ?: return@show
                                    ).extension
                                )
                            intentSend.putExtra(
                                Intent.EXTRA_STREAM, FileUtil.getExportedUriForFile(
                                    requireActivity(),
                                    File(item.file_path)
                                )
                            )
                            intentSend.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            startActivity(intentSend)
                        }

                        FileManagerOption.update_file_time_item -> {
                            onUpdateTimeFile(item)
                        }

                        else -> {}
                    }
                }, {
                    notifyItemChanged(position)
                })
    }

    override fun onOpenFileMenu(position: Int, item: FileItem) {
        ModalBottomSheetDialogFragment.Builder()
            .add(
                OptionRequest(
                    FileManagerOption.open_with_item,
                    getString(R.string.open_with),
                    R.drawable.ic_external,
                    false
                )
            )
            .add(
                OptionRequest(
                    FileManagerOption.share_item,
                    getString(R.string.share),
                    R.drawable.ic_share,
                    false
                )
            )
            .add(
                OptionRequest(
                    FileManagerOption.update_file_time_item,
                    getString(R.string.update_time),
                    R.drawable.ic_recent,
                    false
                )
            )
            .add(
                OptionRequest(
                    FileManagerOption.add_dir_tag_item,
                    if (item.isHasTag) getString(R.string.remove_dir_tag) else getString(
                        R.string.add_dir_tag
                    ),
                    R.drawable.star,
                    false
                )
            )
            .add(
                OptionRequest(
                    FileManagerOption.delete_item,
                    getString(R.string.delete),
                    R.drawable.ic_outline_delete,
                    false
                )
            )
            .header(
                item.file_name,
                R.drawable.file,
                "thumb_file://" + item.file_path
            )
            .columns(2)
            .show(
                childFragmentManager,
                "file_options", { _, option ->
                    notifyItemChanged(position)
                    when (option.id) {
                        FileManagerOption.add_dir_tag_item -> {
                            onDirTag(item)
                        }

                        FileManagerOption.delete_item -> {
                            onDelete(item)
                        }

                        FileManagerOption.open_with_item -> {
                            val intentOpen = Intent(Intent.ACTION_VIEW)
                            intentOpen.setDataAndType(
                                FileUtil.getExportedUriForFile(
                                    requireActivity(),
                                    File(item.file_path ?: return@show)
                                ), MimeTypeMap.getSingleton()
                                    .getMimeTypeFromExtension(File(item.file_path).extension)
                            )
                            intentOpen.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            startActivity(intentOpen)
                        }

                        FileManagerOption.share_item -> {
                            val intentSend = Intent(Intent.ACTION_SEND)
                            intentSend.type = MimeTypeMap.getSingleton()
                                .getMimeTypeFromExtension(
                                    File(
                                        item.file_path ?: return@show
                                    ).extension
                                )
                            intentSend.putExtra(
                                Intent.EXTRA_STREAM, FileUtil.getExportedUriForFile(
                                    requireActivity(),
                                    File(item.file_path)
                                )
                            )
                            intentSend.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            startActivity(intentSend)
                        }

                        FileManagerOption.update_file_time_item -> {
                            onUpdateTimeFile(item)
                        }

                        else -> {}
                    }
                }, {
                    notifyItemChanged(position)
                })
    }

    override fun onOpenFolderMenu(position: Int, item: FileItem) {
        ModalBottomSheetDialogFragment.Builder()
            .add(
                OptionRequest(
                    FileManagerOption.delete_item,
                    getString(R.string.delete),
                    R.drawable.ic_outline_delete,
                    false
                )
            )
            .add(
                OptionRequest(
                    FileManagerOption.fix_dir_time_item,
                    getString(R.string.fix_dir_time),
                    R.drawable.ic_recent,
                    false
                )
            )
            .add(
                OptionRequest(
                    FileManagerOption.add_dir_tag_item,
                    if (item.isHasTag) getString(R.string.remove_dir_tag) else getString(
                        R.string.add_dir_tag
                    ),
                    R.drawable.star,
                    false
                )
            )
            .columns(1)
            .show(
                childFragmentManager,
                "folder_options", { _, option ->
                    notifyItemChanged(position)
                    when (option.id) {
                        FileManagerOption.fix_dir_time_item -> {
                            item.file_path?.let { presenter?.fireFixDirTime(it) }
                        }

                        FileManagerOption.add_dir_tag_item -> {
                            onDirTag(item)
                        }

                        FileManagerOption.delete_item -> {
                            onDelete(item)
                        }

                        else -> {}
                    }
                }, {
                    notifyItemChanged(position)
                })
    }

    override fun onServiceBindEvent(@PlayerStatus status: Int) {
        mAdapter?.onServiceBindEvent(status)
    }
}