package com.deniscerri.ytdl.ui.downloadcard

import android.annotation.SuppressLint
import android.app.Dialog
import android.app.DownloadManager
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.provider.Settings
import android.view.Gravity
import android.view.OrientationEventListener
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.PlayerView
import androidx.navigation.fragment.findNavController
import androidx.paging.filter
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.work.WorkManager
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.database.enums.DownloadType
import com.deniscerri.ytdl.database.models.DownloadItem
import com.deniscerri.ytdl.database.models.ResultItem
import com.deniscerri.ytdl.database.repository.DownloadRepository
import com.deniscerri.ytdl.database.viewmodel.DownloadCardViewModel
import com.deniscerri.ytdl.database.viewmodel.DownloadViewModel
import com.deniscerri.ytdl.database.viewmodel.ResultViewModel
import com.deniscerri.ytdl.database.viewmodel.YTDLPViewModel
import com.deniscerri.ytdl.ui.adapter.ActiveDownloadMinifiedAdapter
import com.deniscerri.ytdl.ui.adapter.GenericDownloadAdapter
import com.deniscerri.ytdl.util.Extensions.setFullScreen
import com.deniscerri.ytdl.util.FloatingNavUtil
import com.deniscerri.ytdl.util.GlassBackdrop
import com.deniscerri.ytdl.util.NotificationUtil
import com.deniscerri.ytdl.util.UiUtil
import com.deniscerri.ytdl.util.VideoPlayerUtil
import com.deniscerri.ytdl.util.YoutubeThumbnail
import com.deniscerri.ytdl.util.WorkerEventBus
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.elevation.SurfaceColors
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.squareup.picasso.Picasso
import it.xabaras.android.recyclerview.swipedecorator.RecyclerViewSwipeDecorator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext


class ResultCardDetailsDialog : BottomSheetDialogFragment(), GenericDownloadAdapter.OnItemClickListener, ActiveDownloadMinifiedAdapter.OnItemClickListener {
    private lateinit var notificationUtil: NotificationUtil
    private lateinit var videoView: PlayerView
    private lateinit var downloadViewModel: DownloadViewModel
    private lateinit var resultViewModel: ResultViewModel
    private lateinit var ytdlpViewModel: YTDLPViewModel
    private lateinit var downloadCardViewModel: DownloadCardViewModel

    private lateinit var activeAdapter: ActiveDownloadMinifiedAdapter
    private lateinit var queuedAdapter: GenericDownloadAdapter

    private lateinit var downloadManager: DownloadManager

    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var dialogView : View
    private lateinit var item: ResultItem
    // YTindir: the blurred cover behind the card's top, and the full screen player
    private var backdrop: GlassBackdrop? = null
    private var fullscreenDialog: Dialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        notificationUtil = NotificationUtil(requireActivity())
        downloadViewModel = ViewModelProvider(this)[DownloadViewModel::class.java]
        resultViewModel = ViewModelProvider(this)[ResultViewModel::class.java]
        ytdlpViewModel = ViewModelProvider(this)[YTDLPViewModel::class.java]
        downloadCardViewModel = ViewModelProvider(requireActivity())[DownloadCardViewModel::class.java]
        downloadManager = requireContext().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // Inflate the layout to use as dialog or embedded fragment
        dialogView =  inflater.inflate(R.layout.result_card_details, container, false)
        return dialogView
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        return dialog
    }


    @SuppressLint("RestrictedApi", "SetTextI18n", "UseGetLayoutInflater")
    override fun setupDialog(dialog: Dialog, style: Int) {
        super.setupDialog(dialog, style)
        val view = LayoutInflater.from(context).inflate(R.layout.result_card_details, null)
        dialog.setContentView(view)
        // YTindir: the navigation bar in the glass card's colour
        dialog.window?.navigationBarColor = ContextCompat.getColor(requireContext(), R.color.glass_sheet_bg)

        dialog.setOnShowListener {
            val sheet = dialogView.parent as View
            val behavior = BottomSheetBehavior.from(sheet)
            // YTindir: the glass card's colour, round top corners and the blurred cover behind its top
            backdrop = FloatingNavUtil.styleGlassSheet(sheet, dialogView).also { b ->
                if (::item.isInitialized) b.load(item.thumb)
            }
            val displayMetrics = DisplayMetrics()
            requireActivity().windowManager.defaultDisplay.getMetrics(displayMetrics)
            if(resources.getBoolean(R.bool.isTablet) || resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE){
                dialog.setFullScreen()
            } else {
                // the whole card at once, under the app's top bar; a swipe down closes it
                behavior.skipCollapsed = true
                behavior.maxHeight = FloatingNavUtil.glassSheetMaxHeight(requireActivity())
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                sheet.requestLayout()
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val i = if (Build.VERSION.SDK_INT >= 33){
            arguments?.getParcelable("result", ResultItem::class.java)
        }else{
            arguments?.getParcelable<ResultItem>("result")
        }

        if (i == null) {
            dismiss()
            return
        }

        item = i

        //remove outdated player url of 1hr so it can refetch it in the player
        // YTindir: creationTime is in seconds; a link older than an hour has expired
        if (item.creationTime < System.currentTimeMillis() / 1000 - 3600) item.urls = ""

        activeAdapter = ActiveDownloadMinifiedAdapter(this,requireActivity())
        queuedAdapter = GenericDownloadAdapter(this,requireActivity())

        val downloadThumb = view.findViewById<Chip>(R.id.download_thumb)
        val shareLink = view.findViewById<Chip>(R.id.share_link)
        videoView = view.findViewById(R.id.video_view)
        // YTindir: the cover in the player's overlay: over the video's surface (a SurfaceView shows black
        // until its first frame, even under a view behind it) and under the controls. It never sizes the
        // player, so hiding it can't fold the player up.
        val cover = ImageView(requireContext()).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        videoView.overlayFrameLayout?.addView(cover, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val playerError = view.findViewById<TextView>(R.id.player_error)
        val title = view.findViewById<TextView>(R.id.title)
        val bottomInfo = view.findViewById<TextView>(R.id.bottom_info)
        val downloadMusic = view.findViewById<Button>(R.id.download_music)
        val downloadVideo = view.findViewById<Button>(R.id.download_video)

        val runningRecycler = view.findViewById<RecyclerView>(R.id.running_recycler)
        val running = view.findViewById<TextView>(R.id.running)
        val queuedRecycler = view.findViewById<RecyclerView>(R.id.queued_recycler)
        val queued = view.findViewById<TextView>(R.id.queued)

        runningRecycler.adapter = activeAdapter
        runningRecycler.layoutManager = GridLayoutManager(context, 1)

        val preferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        if (preferences.getBoolean("swipe_gestures", true)){
            val itemTouchHelper = ItemTouchHelper(simpleCallback)
            itemTouchHelper.attachToRecyclerView(queuedRecycler)
        }

        queuedRecycler.adapter = queuedAdapter
        queuedRecycler.layoutManager = GridLayoutManager(context, resources.getInteger(R.integer.grid_size))

        lifecycleScope.launch {
            downloadViewModel.activeDownloads.map { it.filter { d -> d.url == item.url } }.collectLatest {
                delay(500)
                activeAdapter.submitList(it)
                if (it.isEmpty()){
                    running.visibility = View.GONE
                    runningRecycler.visibility = View.GONE
                }else{
                    running.visibility = View.VISIBLE
                    runningRecycler.visibility = View.VISIBLE
                }
            }
        }

        WorkManager.getInstance(requireContext())
            .getWorkInfosByTagLiveData("download")
            .observe(viewLifecycleOwner){ list ->
                list.forEach {work ->
                    if (work == null) return@forEach
                    val id = work.progress.getLong("id", 0L)
                    if(id == 0L) return@forEach

                    val progress = work.progress.getInt("progress", 0)
                    val progressBar = view.findViewWithTag<LinearProgressIndicator>("$id##progress")
                    requireActivity().runOnUiThread {
                        try {
                            progressBar?.setProgressCompat(progress, true)
                        }catch (ignored: Exception) {}
                    }
                }
            }

        lifecycleScope.launch {
            downloadViewModel.queuedDownloads.map { it.filter { d -> d.url == item.url } }.collectLatest {
                queuedAdapter.submitData(it)
            }
        }

        queuedAdapter.addLoadStateListener { loadState ->
            lifecycleScope.launch {
                if (loadState.append.endOfPaginationReached )
                {
                    if (queuedAdapter.itemCount < 1){
                        queued.visibility = View.GONE
                        queuedRecycler.visibility = View.GONE
                    }else{
                        queued.visibility = View.VISIBLE
                        queuedRecycler.visibility = View.VISIBLE
                    }
                }
            }
        }


        downloadThumb.isVisible = item.thumb.isNotBlank()
        // YTindir: the largest cover the video has (maxresdefault, else the next size), not the list's small one
        downloadThumb.setOnClickListener {
            lifecycleScope.launch {
                val largest = withContext(Dispatchers.IO) {
                    YoutubeThumbnail.largestUrl(item.url) ?: YoutubeThumbnail.largestUrl(item.thumb)
                }
                runCatching { UiUtil.openLinkIntent(requireContext(), largest ?: item.thumb) }
            }
        }

        shareLink.isVisible = item.url.isNotBlank()
        shareLink.setOnClickListener {
            runCatching {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, item.url)
                    if (item.title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, item.title)
                }
                startActivity(Intent.createChooser(send, getString(R.string.share)))
            }
        }

        // YTindir: the title and "channel · site 🔗" centred, as on the download card: the site opens the
        // link, the link icon copies it
        title.text = item.title.ifBlank { item.url }
        GlassCard.bindMeta(bottomInfo, item.author, item.url, showLink = true)
        bottomInfo.isVisible = bottomInfo.text.isNotBlank()

        // the cover until the video's first frame (it stays for a sound-only stream)
        if (item.thumb.isNotBlank()) {
            runCatching { Picasso.get().load(item.thumb).fit().centerCrop().into(cover) }
        }
        backdrop?.load(item.thumb)

        downloadMusic.setOnClickListener {
            onButtonClick(DownloadType.audio)
        }
        downloadMusic.setOnLongClickListener {
            onButtonClick(DownloadType.audio)
            true
        }

        downloadVideo.setOnClickListener {
            onButtonClick(DownloadType.video)
        }
        downloadVideo.setOnLongClickListener {
            onButtonClick(DownloadType.video)
            true
        }


        val player = VideoPlayerUtil.buildPlayer(requireContext(), seekIncrementMs = 10_000L)
        videoView.player = player

        val loading = view.findViewById<View>(R.id.loading)

        // YTindir: the links to play: the ones the result already has, else NewPipe's (YouTube) or yt-dlp's.
        // A stream that won't play gets one more try with fresh links from yt-dlp before the note shows.
        var retried = false
        fun play(fresh: Boolean, startAt: Long = 0L) {
            playerError.isVisible = false
            loading.isVisible = true
            lifecycleScope.launch {
                try {
                    val data = withContext(Dispatchers.IO) {
                        if (fresh || item.urls.isBlank()) {
                            resultViewModel.getStreamingUrlAndChapters(item.url, skipNewPipe = fresh)
                        } else {
                            Pair(item.urls.split("\n"), null)
                        }
                    }

                    val urls = data.first.filter { it.isNotBlank() }
                    if (urls.isEmpty()) throw Exception("No Data found!")

                    val factory = DefaultMediaSourceFactory(requireContext())
                    if (urls.size >= 2) {
                        val first: MediaSource = factory.createMediaSource(MediaItem.fromUri(Uri.parse(urls[0])))
                        val second: MediaSource = factory.createMediaSource(MediaItem.fromUri(Uri.parse(urls[1])))
                        player.setMediaSource(MergingMediaSource(first, second))
                    } else {
                        player.setMediaItem(MediaItem.fromUri(Uri.parse(urls[0])))
                    }

                    if (startAt > 0) player.seekTo(startAt)
                    player.prepare()
                    player.play()
                } catch (e: Exception) {
                    e.printStackTrace()
                    if (!fresh && !retried) {
                        retried = true
                        play(fresh = true)
                    } else {
                        loading.isVisible = false
                        playerError.isVisible = true
                    }
                }
            }
        }

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> loading.isVisible = true
                    Player.STATE_READY, Player.STATE_ENDED -> loading.isVisible = false
                    else -> {}
                }
            }

            override fun onRenderedFirstFrame() {
                cover.isVisible = false
            }

            // a video stream that came without its sound (the saved or NewPipe's links): one more try with
            // yt-dlp's, which give the picture and the sound together
            override fun onTracksChanged(tracks: Tracks) {
                if (tracks.groups.isEmpty() || retried) return
                if (tracks.containsType(C.TRACK_TYPE_VIDEO) && !tracks.containsType(C.TRACK_TYPE_AUDIO)) {
                    retried = true
                    item.urls = ""
                    val position = player.currentPosition
                    player.stop()
                    player.clearMediaItems()
                    play(fresh = true, startAt = position)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                error.printStackTrace()
                cover.isVisible = true
                if (!retried) {
                    retried = true
                    item.urls = ""
                    player.stop()
                    player.clearMediaItems()
                    play(fresh = true)
                } else {
                    loading.isVisible = false
                    playerError.isVisible = true
                }
            }
        })

        // YTindir: full screen: the same player in a black window over everything
        videoView.setFullscreenButtonClickListener { full ->
            if (full) enterFullscreen()
        }

        play(fresh = false)

        startOrientationWatch()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WorkerEventBus.events.collectLatest { event ->
                    val progressBar = requireView().findViewWithTag<LinearProgressIndicator>("${event.downloadItemID}##progress")
                    val outputText = requireView().findViewWithTag<TextView>("${event.downloadItemID}##output")

                    requireActivity().runOnUiThread {
                        try {
                            progressBar?.setProgressCompat(event.progress, true)
                            outputText?.text = event.output
                        }catch (ignored: Exception) {}
                    }
                }
            }
        }
    }

    private fun onButtonClick(type: DownloadType){
        if (sharedPreferences.getBoolean("download_card", true)) {
            val bundle = Bundle()
            downloadCardViewModel.setResultItem(item)
            downloadCardViewModel.setDownloadItem(null)
            bundle.putSerializable("type", type)
            findNavController().navigateUp()
            findNavController().navigate(R.id.downloadBottomSheetDialog, bundle)
        } else {
            lifecycleScope.launch{
                val downloadItem = withContext(Dispatchers.IO){
                    downloadViewModel.createDownloadItemFromResult(
                        result = item,
                        givenType = type)
                }
                downloadViewModel.queueDownloads(listOf(downloadItem))
                findNavController().navigateUp()
            }
        }
    }

    override fun onDestroyView() {
        stopOrientationWatch()
        super.onDestroyView()
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        cleanUp()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        cleanUp()
    }


    private fun cleanUp(){
        stopOrientationWatch()
        kotlin.runCatching {
            val player = videoView.player ?: fullscreenPlayerView?.player
            fullscreenDialog?.setOnDismissListener(null)
            fullscreenDialog?.dismiss()
            fullscreenDialog = null
            fullscreenPlayerView = null
            player?.stop()
            player?.release()
        }
    }

    private var fullscreenPlayerView: PlayerView? = null

    /** YTindir: the full screen player's settings: speed, and the audio track when there is more than one */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun showFullscreenSettings(playerView: PlayerView, player: Player) {
        val tag = "ytindir_player_settings"
        playerView.findViewWithTag<View>(tag)?.let { playerView.removeView(it); return }
        val context = playerView.context
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val scrim = FrameLayout(context).apply {
            this.tag = tag
            isClickable = true
        }
        fun close() {
            playerView.removeView(scrim)
            playerView.controllerShowTimeoutMs = 3000
            playerView.showController()
        }
        scrim.setOnClickListener { close() }

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = ContextCompat.getDrawable(context, R.drawable.bg_player_panel)
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        fun label(text: String) = TextView(context).apply {
            this.text = text
            setTextColor(0xB3FFFFFF.toInt())
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            letterSpacing = 0.06f
            isAllCaps = true
        }
        fun option(text: String, selected: Boolean, pick: () -> Unit) = TextView(context).apply {
            this.text = text
            isSelected = selected
            background = ContextCompat.getDrawable(context, R.drawable.bg_player_option)
            setTextColor(ContextCompat.getColorStateList(context, R.color.player_option_text))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener {
                pick()
                close()
            }
        }

        // speed
        panel.addView(label(getString(R.string.exo_controls_playback_speed)))
        val speedNames = resources.getStringArray(R.array.exo_controls_playback_speeds)
        val speeds = floatArrayOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        val speedRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val current = player.playbackParameters.speed
        speeds.forEachIndexed { index, speed ->
            val name = speedNames.getOrNull(index) ?: "${speed}x"
            speedRow.addView(option(name, kotlin.math.abs(current - speed) < 0.01f) { player.setPlaybackSpeed(speed) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginEnd = dp(6) })
        }
        panel.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(speedRow)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(8) })

        // audio tracks (a dubbed video's languages)
        val names = DefaultTrackNameProvider(resources)
        val audio = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { group ->
            (0 until group.length).filter { group.isTrackSupported(it) }.map { group to it }
        }
        if (audio.size > 1) {
            panel.addView(label(getString(R.string.exo_track_selection_title_audio)),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(14) })
            val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            audio.forEach { (group, index) ->
                list.addView(option(names.getTrackName(group.getTrackFormat(index)), group.isTrackSelected(index)) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                        .build()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(6) })
            }
            panel.addView(android.widget.ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                addView(list)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(8) })
        }

        scrim.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(dp(12), dp(12), dp(12), dp(56))
        })
        playerView.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT))
        // the controls stay while the panel is open
        playerView.controllerShowTimeoutMs = 0
        playerView.showController()
    }
    private var fullscreenRoot: View? = null
    // the full screen video's turn on an upright screen: 90 for a phone turned to the left, -90 to the right
    private var fullscreenTurn = 90f

    private var orientationListener: OrientationEventListener? = null
    private var savedOrientation: Int? = null
    private var sensorTurn = 0f
    private var pendingTurn: Float? = null
    private var pendingSince = 0L

    /**
     * YTindir: the activity is rebuilt when the screen turns, which would close the player (and crashed
     * the app). While the card is open on an upright phone the screen keeps its orientation, and turning
     * the phone sideways (with auto-rotate on) opens the video in full screen, turned to match; turning
     * it back upright returns it to the card.
     */
    private fun startOrientationWatch() {
        val activity = activity ?: return
        if (resources.getBoolean(R.bool.isTablet) ||
            resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) return
        if (savedOrientation == null) {
            savedOrientation = activity.requestedOrientation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        }
        if (orientationListener != null) return
        orientationListener = object : OrientationEventListener(requireContext()) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val turn = when (orientation) {
                    in 0..25, in 335..359 -> 0f
                    in 60..120 -> -90f
                    in 240..300 -> 90f
                    else -> return
                }
                val now = System.currentTimeMillis()
                if (turn != pendingTurn) {
                    pendingTurn = turn
                    pendingSince = now
                    return
                }
                // the same side for a moment, not a shake
                if (now - pendingSince < 350 || turn == sensorTurn) return
                sensorTurn = turn
                onPhoneTurned(turn)
            }
        }.also { if (it.canDetectOrientation()) it.enable() }
    }

    private fun stopOrientationWatch() {
        orientationListener?.disable()
        orientationListener = null
        savedOrientation?.let { saved -> runCatching { activity?.requestedOrientation = saved } }
        savedOrientation = null
    }

    private fun autoRotateOn(): Boolean = runCatching {
        Settings.System.getInt(requireContext().contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    }.getOrDefault(false)

    private fun onPhoneTurned(turn: Float) {
        if (!isAdded || !autoRotateOn()) return
        val fullDialog = fullscreenDialog
        if (turn == 0f) {
            fullDialog?.dismiss()
            return
        }
        fullscreenTurn = turn
        if (fullDialog != null) {
            fullscreenRoot?.requestLayout()
            return
        }
        val player = videoView.player ?: return
        val size = player.videoSize
        if (size.width > 0 && size.height > 0 && size.width * size.pixelWidthHeightRatio > size.height) {
            videoView.setFullscreenButtonState(true)
        }
    }

    /**
     * YTindir: the player in full screen, in a black window of its own, so the card and the activity stay
     * as they are (no rotation, which would rebuild them). A wide video on an upright screen is turned
     * sideways: the phone is turned to watch it, as in any player. Back or the button returns it to the card.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun enterFullscreen() {
        val player = videoView.player ?: return
        if (fullscreenDialog != null) return
        val context = requireContext()
        // inflated with the activity's theme, so the bar takes the app's green
        val root = LayoutInflater.from(context).inflate(R.layout.ytindir_player_fullscreen, null) as FrameLayout
        val fullView = root.findViewById<PlayerView>(R.id.fullscreen_video_view)
        val fullDialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        fullDialog.setContentView(root)
        fullDialog.window?.let { window ->
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }

        // the settings (speed, audio track) in a panel inside the player, so it turns with a turned video
        // (media3's own menu is a popup window, which stays upright at the screen's edge)
        fullView.findViewById<View>(R.id.exo_settings)?.setOnClickListener {
            showFullscreenSettings(fullView, player)
        }

        fullView.setFullscreenButtonClickListener { full ->
            if (!full) fullDialog.dismiss()
        }
        fullView.setFullscreenButtonState(true)

        fullDialog.setOnDismissListener {
            fullscreenDialog = null
            fullscreenPlayerView = null
            fullscreenRoot = null
            // the next time (the button on an upright phone) the usual turn
            if (sensorTurn == 0f) fullscreenTurn = 90f
            runCatching {
                PlayerView.switchTargetView(player, fullView, videoView)
                videoView.setFullscreenButtonState(false)
            }
        }

        // a wide video on an upright screen: turned a quarter, filling the screen's length
        val size = player.videoSize
        val wide = size.width > 0 && size.height > 0 && size.width * size.pixelWidthHeightRatio > size.height
        root.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val w = v.width
            val h = v.height
            val turn = wide && h > w
            val rotation = if (turn) fullscreenTurn else 0f
            val lp = fullView.layoutParams as FrameLayout.LayoutParams
            val targetW = if (turn) h else ViewGroup.LayoutParams.MATCH_PARENT
            val targetH = if (turn) w else ViewGroup.LayoutParams.MATCH_PARENT
            if (lp.width != targetW || lp.height != targetH || fullView.rotation != rotation) {
                v.post {
                    fullView.rotation = rotation
                    fullView.layoutParams = FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER)
                }
            }
        }

        fullscreenDialog = fullDialog
        fullscreenPlayerView = fullView
        fullscreenRoot = root
        PlayerView.switchTargetView(player, videoView, fullView)
        fullDialog.show()
    }

    private fun removeQueuedItem(id: Long){
        lifecycleScope.launch {
            val item = withContext(Dispatchers.IO){
                downloadViewModel.getItemByID(id)
            }
            val deleteDialog = MaterialAlertDialogBuilder(requireContext())
            deleteDialog.setTitle(getString(R.string.you_are_going_to_delete) + " \"" + item.title + "\"!")
            deleteDialog.setNegativeButton(getString(R.string.cancel)) { dialogInterface: DialogInterface, _: Int -> dialogInterface.cancel() }
            deleteDialog.setPositiveButton(getString(R.string.ok)) { _: DialogInterface?, _: Int ->
                item.status = DownloadRepository.Status.Cancelled.toString()
                lifecycleScope.launch(Dispatchers.IO){
                    downloadViewModel.updateDownload(item)
                }

                Snackbar.make(requireView().rootView, getString(R.string.cancelled) + ": " + item.title, Snackbar.LENGTH_LONG)
                    .setAction(getString(R.string.undo)) {
                        lifecycleScope.launch(Dispatchers.IO) {
                            downloadViewModel.deleteDownload(item.id)
                            downloadViewModel.queueDownloads(listOf(item))
                        }
                    }.show()
            }
            deleteDialog.show()
        }
    }

    private var simpleCallback: ItemTouchHelper.SimpleCallback =
        object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder
            ): Boolean {
                return false
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val itemID = viewHolder.itemView.tag.toString().toLong()
                when (direction) {
                    ItemTouchHelper.LEFT -> {
                        lifecycleScope.launch {
                            val deletedItem = withContext(Dispatchers.IO){
                                downloadViewModel.getItemByID(itemID)
                            }
                            queuedAdapter.notifyItemChanged(viewHolder.bindingAdapterPosition)
                            removeQueuedItem(deletedItem.id)
                        }
                    }

                }
            }

            override fun onChildDraw(
                c: Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean
            ) {
                RecyclerViewSwipeDecorator.Builder(
                    requireContext(),
                    c,
                    recyclerView,
                    viewHolder,
                    dX,
                    dY,
                    actionState,
                    isCurrentlyActive
                )
                    .addSwipeLeftBackgroundColor(Color.RED)
                    .addSwipeLeftActionIcon(R.drawable.baseline_delete_24)
                    .addSwipeRightBackgroundColor(
                        MaterialColors.getColor(
                            requireContext(),
                            R.attr.colorOnSurfaceInverse, Color.TRANSPARENT
                        )
                    )
                    .create()
                    .decorate()
                super.onChildDraw(
                    c,
                    recyclerView,
                    viewHolder,
                    dX,
                    dY,
                    actionState,
                    isCurrentlyActive
                )
            }
        }

    override fun onActionButtonClick(itemID: Long) {
        removeQueuedItem(itemID)
    }

    override fun onCardClick(itemID: Long) {
        lifecycleScope.launch {
            val item = withContext(Dispatchers.IO){
                downloadViewModel.getItemByID(itemID)
            }

            UiUtil.showDownloadItemDetailsCard(
                item,
                requireActivity(),
                DownloadRepository.Status.valueOf(item.status),
                ytdlpViewModel,
                sharedPreferences,
                removeItem = { it: DownloadItem, sheet: BottomSheetDialog ->
                    sheet.hide()
                    removeQueuedItem(itemID)
                },
                downloadItem = {
                    runBlocking{
                        downloadViewModel.queueDownloads(listOf(it))
                    }
                },
                longClickDownloadButton = {
                    downloadCardViewModel.setResultItem(downloadViewModel.createResultItemFromDownload(it))
                    downloadCardViewModel.setDownloadItem(it)

                    findNavController().navigate(R.id.downloadBottomSheetDialog, bundleOf(
                        Pair("type", it.type)
                    )
                    )
                },
                scheduleButtonClick = {}
            )
        }
    }

    override fun onCardSelect(isChecked: Boolean, position: Int) {}

    override fun onCancelClick(itemID: Long) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO){
                downloadViewModel.cancelDownload(itemID)
            }
        }
    }

    override fun onPauseClick(itemID: Long, position: Int) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO){
                downloadViewModel.pauseDownload(itemID)
            }
            activeAdapter.notifyItemChanged(position)
        }
    }

    override fun onResumeClick(itemID: Long, position: Int) {
        downloadViewModel.resumeDownload(itemID)
    }

    override fun onCardClick() {
        this.dismiss()
        findNavController().navigate(
            R.id.downloadQueueMainFragment
        )
    }
}
