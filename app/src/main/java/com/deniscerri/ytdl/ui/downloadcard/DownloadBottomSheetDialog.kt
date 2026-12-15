package com.deniscerri.ytdl.ui.downloadcard

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.DialogInterface
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.deniscerri.ytdl.R
import com.deniscerri.ytdl.database.enums.DownloadType
import com.deniscerri.ytdl.database.models.DownloadItem
import com.deniscerri.ytdl.database.models.ResultItem
import com.deniscerri.ytdl.database.repository.DownloadRepository
import com.deniscerri.ytdl.database.viewmodel.CommandTemplateViewModel
import com.deniscerri.ytdl.database.viewmodel.DownloadCardViewModel
import com.deniscerri.ytdl.database.viewmodel.DownloadViewModel
import com.deniscerri.ytdl.database.viewmodel.FormatViewModel
import com.deniscerri.ytdl.database.viewmodel.HistoryViewModel
import com.deniscerri.ytdl.database.viewmodel.ResultViewModel
import com.deniscerri.ytdl.receiver.ShareActivity
import com.deniscerri.ytdl.ui.BaseActivity
import com.deniscerri.ytdl.ui.more.cookies.WebViewActivity
import com.deniscerri.ytdl.util.SiteImages
import com.deniscerri.ytdl.util.UiUtil
import com.deniscerri.ytdl.util.Extensions.isYoutubeURL
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.deniscerri.ytdl.util.FloatingNavUtil
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import com.squareup.picasso.Picasso
import android.content.res.ColorStateList
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URL


class DownloadBottomSheetDialog : BottomSheetDialogFragment() {
    private lateinit var tabLayout: TabLayout
    private lateinit var viewPager2: ViewPager2
    private lateinit var fragmentAdapter : DownloadFragmentAdapter
    private lateinit var downloadViewModel: DownloadViewModel
    private lateinit var historyViewModel: HistoryViewModel
    private lateinit var resultViewModel: ResultViewModel
    private lateinit var downloadCardViewModel: DownloadCardViewModel
    private lateinit var behavior: BottomSheetBehavior<View>
    private lateinit var commandTemplateViewModel : CommandTemplateViewModel
    private lateinit var sharedPreferences : SharedPreferences
    private lateinit var updateItem : Button
    private lateinit var view: View
    private lateinit var shimmerLoading :ShimmerFrameLayout
    private lateinit var title : TextView
    private lateinit var shimmerLoadingSubtitle : ShimmerFrameLayout
    private lateinit var subtitle : TextView
    private lateinit var parentActivity: BaseActivity


    private lateinit var result: ResultItem
    private lateinit var type: DownloadType
    private var ignoreDuplicates: Boolean = false
    private var disableUpdateData : Boolean = false
    private var currentDownloadItem: DownloadItem? = null
    private var incognito: Boolean = false

    // YTindir: recreated (e.g. after rotation): the quick list doesn't open by itself again
    private var restored = false
    // YTindir: the link's data the card's header shows (the newest that arrived)
    private var headerResult: ResultItem? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restored = savedInstanceState != null
        downloadViewModel = ViewModelProvider(requireActivity())[DownloadViewModel::class.java]
        historyViewModel = ViewModelProvider(requireActivity())[HistoryViewModel::class.java]
        resultViewModel = ViewModelProvider(requireActivity())[ResultViewModel::class.java]
        commandTemplateViewModel = ViewModelProvider(requireActivity())[CommandTemplateViewModel::class.java]
        downloadCardViewModel = ViewModelProvider(requireActivity())[DownloadCardViewModel::class.java]
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())

        val res = downloadCardViewModel.resultItem
        val dwl = downloadCardViewModel.downloadItem

        type = arguments?.getSerializable("type") as DownloadType
        disableUpdateData = arguments?.getBoolean("disableUpdateData") == true
        ignoreDuplicates = arguments?.getBoolean("ignore_duplicates") == true

        if (res == null){
            dismiss()
            return
        }
        result = res
        currentDownloadItem = dwl
        incognito = currentDownloadItem?.incognito ?: sharedPreferences.getBoolean("incognito", false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val downloadItem = getDownloadItem()
        downloadCardViewModel.setResultItem(result)
        downloadCardViewModel.setDownloadItem(downloadItem)
        arguments?.putSerializable("type", downloadItem.type)
    }

    /**
     * YTindir: a swipe down, a tap outside or Back (all of them cancel()) doesn't throw away cuts or a
     * crop set in the card: it asks first. Downloading (dismiss()) closes it as before.
     */
    private inner class GuardedDialog : BottomSheetDialog(requireContext(), theme) {
        private var asking = false
        override fun cancel() {
            if (!hasUnsavedChanges()) {
                super.cancel()
                return
            }
            // a swipe hid the card: back up while the question is asked
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            if (asking) return
            asking = true
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.discard_card_title)
                .setMessage(R.string.discard_card_message)
                .setPositiveButton(R.string.discard_card_close) { _, _ -> closeAnyway() }
                .setNegativeButton(R.string.discard_card_keep, null)
                .setOnDismissListener { asking = false }
                .show()
        }
        fun closeAnyway() = super.cancel()
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog = GuardedDialog()

    /** cuts or a crop set on the audio or video tab */
    private fun hasUnsavedChanges(): Boolean {
        if (!this::fragmentAdapter.isInitialized) return false
        return (0..1).any { position ->
            runCatching {
                val item = fragmentAdapter.getDownloadItem(position)
                item.downloadSections.isNotBlank() || item.videoPreferences.cropValues.isNotBlank()
            }.getOrDefault(false)
        }
    }

    @SuppressLint("RestrictedApi", "InflateParams")
    override fun setupDialog(dialog: Dialog, style: Int) {
        super.setupDialog(dialog, style)
        view = LayoutInflater.from(context).inflate(R.layout.download_bottom_sheet, null)
        dialog.setContentView(view)
        // YTindir: the navigation bar in the card's own colour
        dialog.window?.navigationBarColor = ContextCompat.getColor(requireContext(), R.color.glass_sheet_bg)
        parentActivity = activity as BaseActivity

        dialog.setOnShowListener {
            behavior = BottomSheetBehavior.from(view.parent as View)
            // YTindir: the glass card: its own colour, rounder corners, the blurred cover behind its top
            FloatingNavUtil.styleGlassSheet(view.parent as? View, view)
            val displayMetrics = DisplayMetrics()
            requireActivity().windowManager.defaultDisplay.getMetrics(displayMetrics)
            if(resources.getBoolean(R.bool.isTablet) || resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE){
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.peekHeight = displayMetrics.heightPixels
            } else {
                // YTindir: the whole card on the screen in every tab, down to the link at the bottom,
                // instead of a card cut at the peek height that has to be pulled up; a swipe down closes it
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }

        tabLayout = view.findViewById(R.id.download_tablayout)
        viewPager2 = view.findViewById(R.id.download_viewpager)
        updateItem = view.findViewById(R.id.update_item)
        viewPager2.isUserInputEnabled = sharedPreferences.getBoolean("swipe_gestures_download_card", true)


        //loading shimmers
        shimmerLoading = view.findViewById(R.id.shimmer_loading_title)
        title = view.findViewById(R.id.bottom_sheet_title)
        shimmerLoadingSubtitle = view.findViewById(R.id.shimmer_loading_subtitle)
        subtitle = view.findViewById(R.id.bottom_sheet_subtitle)

        // YTindir: the video's cover, title and channel at the top of the card; a tap on the title edits it
        bindHeader(currentDownloadItem?.title?.takeIf { it.isNotBlank() } ?: result.title,
            currentDownloadItem?.author?.takeIf { it.isNotBlank() } ?: result.author, result)
        title.setOnClickListener { editTitleAuthor() }

        shimmerLoading.setOnClickListener {
            lifecycleScope.launch {
                resultViewModel.cancelUpdateItemData()
                (updateItem.parent as LinearLayout).visibility = View.VISIBLE
            }
        }


        (viewPager2.getChildAt(0) as? RecyclerView)?.apply {
            isNestedScrollingEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }

        var commandTemplateNr = 0
        lifecycleScope.launch{
            withContext(Dispatchers.IO){
                commandTemplateNr = commandTemplateViewModel.getTotalNumber()
                if (!Patterns.WEB_URL.matcher(result.url).matches()) commandTemplateNr++
                // YTindir: for links the third tab is Image, which needs no template
                if(commandTemplateNr <= 0 && !Patterns.WEB_URL.matcher(result.url).matches()){
                    (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(2)?.isClickable = true
                    (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(2)?.alpha = 0.3f
                }
            }
        }

        //check if the item has formats and its audio-only
        val formats = result.formats
        var isAudioOnly = formats.isNotEmpty() && formats.none { !it.format_note.contains("audio") }
        if (isAudioOnly){
            (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(1)?.isClickable = true
            (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(1)?.alpha = 0.3f
        }

        val imageTabAvailable = Patterns.WEB_URL.matcher(result.url).matches() && !result.url.isYoutubeURL()

        //remove outdated player url of 1hr so it can refetch it in the cut player
        if (result.creationTime > System.currentTimeMillis() - 3600000) result.urls = ""
        // YTindir: a new YouTube download opens on the quick list (unless it's turned off in the settings),
        // in the tab the card opens on; it fills in as the data and formats arrive
        // (a new card starts with the quick list again on its format field, a restored one keeps the choice)
        // (FORMAT_LIST=none from the app that shared the link: the user chose All options in its quick download
        // menu, so the card opens without the quick list and its format field opens the full format list)
        val quickListOff = arguments?.getString("format_list") == "none"
        if (!restored) ViewModelProvider(requireActivity())[FormatViewModel::class.java].quickListSkipped.value = quickListOff
        // YTindir: the glass card shows the qualities itself (capsules), so the quick list no longer opens over it
        ViewModelProvider(requireActivity())[FormatViewModel::class.java].quickAutoOpen.value = null

        val fragmentManager = parentFragmentManager
        fragmentAdapter = DownloadFragmentAdapter(
            fragmentManager,
            lifecycle,
            result,
            currentDownloadItem,
            nonSpecific = result.url.endsWith(".txt"),
            isIncognito = incognito,
            showCommand = !Patterns.WEB_URL.matcher(result.url).matches(),
            showImage = imageTabAvailable
        )

        viewPager2.adapter = fragmentAdapter
        viewPager2.isSaveFromParentEnabled = false

        view.post {
            when(type) {
                DownloadType.audio -> {
                    tabLayout.getTabAt(0)!!.select()
                    viewPager2.setCurrentItem(0, false)
                }
                DownloadType.video -> {
                    if (isAudioOnly){
                        tabLayout.getTabAt(0)!!.select()
                        viewPager2.setCurrentItem(0, false)
                        Toast.makeText(context, getString(R.string.audio_only_item), Toast.LENGTH_SHORT).show()
                    }else{
                        tabLayout.getTabAt(1)!!.select()
                        viewPager2.setCurrentItem(1, false)
                    }
                }
                DownloadType.image -> {
                    // YTindir: the Image tab (gallery-dl) only exists for links
                    val imageTab = if (imageTabAvailable) 2 else if (isAudioOnly) 0 else 1
                    tabLayout.getTabAt(imageTab)!!.select()
                    viewPager2.setCurrentItem(imageTab, false)
                }
                else -> {
                    if (Patterns.WEB_URL.matcher(result.url).matches()) {
                        // YTindir: no command downloads for links, fall back to video (or audio)
                        val fallbackTab = if (isAudioOnly) 0 else 1
                        tabLayout.getTabAt(fallbackTab)!!.select()
                        viewPager2.setCurrentItem(fallbackTab, false)
                    } else {
                        tabLayout.getTabAt(2)!!.select()
                        viewPager2.postDelayed( {
                            viewPager2.setCurrentItem(2, false)
                        }, 200)
                    }
                }
            }

            // YTindir: for normal links the command tab becomes the Image tab (gallery-dl);
            // gallery-dl has nothing for YouTube, so there it stays hidden
            if (imageTabAvailable) {
                tabLayout.getTabAt(2)?.setText(R.string.image)
            } else if (Patterns.WEB_URL.matcher(result.url).matches()) {
                (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(2)?.visibility = View.GONE
                // two tabs: a narrower pill
                tabLayout.layoutParams = tabLayout.layoutParams.apply { width = (220 * resources.displayMetrics.density).toInt() }
            }

            //check if the item is coming from a text file
            val isCommandOnly = (type == DownloadType.command && !Patterns.WEB_URL.matcher(result.url).matches())
            if (isCommandOnly){
                (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(0)?.isClickable = false
                (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(0)?.alpha = 0.3f

                (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(1)?.isClickable = false
                (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(1)?.alpha = 0.3f

                (updateItem.parent as LinearLayout).visibility = View.GONE
            }
        }

        sharedPreferences.edit(commit = true) {
            putString("last_used_download_type",
                type.toString())
        }


        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                if (tab!!.position == 2 && commandTemplateNr == 0 && !Patterns.WEB_URL.matcher(result.url).matches()){
                    tabLayout.selectTab(tabLayout.getTabAt(1))
                    val s = Snackbar.make(view, getString(R.string.add_template_first), Snackbar.LENGTH_LONG)
                    val snackbarView: View = s.view
                    val snackTextView = snackbarView.findViewById<View>(com.google.android.material.R.id.snackbar_text) as TextView
                    snackTextView.maxLines = 9999999
                    s.setAction(R.string.new_template){
                        UiUtil.showCommandTemplateCreationOrUpdatingSheet(
                            item = null, context = requireActivity(), lifeCycle = this@DownloadBottomSheetDialog, commandTemplateViewModel = commandTemplateViewModel,
                            newTemplate = {
                                commandTemplateNr = 1
                                (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(2)?.isClickable = true
                                (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(2)?.alpha = 1f
                                tabLayout.selectTab(tabLayout.getTabAt(2))
                            },
                            dismissed = {

                            }
                        )
                    }
                    s.show()
                }else if (tab.position == 1 && isAudioOnly){
                    tabLayout.selectTab(tabLayout.getTabAt(0))
                    Toast.makeText(context, getString(R.string.audio_only_item), Toast.LENGTH_SHORT).show()
                }
                else{
                    viewPager2.setCurrentItem(tab.position, false)
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {
            }

            override fun onTabReselected(tab: TabLayout.Tab?) {
            }
        })

        viewPager2.registerOnPageChangeCallback(object: ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                tabLayout.selectTab(tabLayout.getTabAt(position))
                runCatching {
                    sharedPreferences.edit(commit = true) {
                        putString("last_used_download_type",
                            listOf(DownloadType.audio, DownloadType.video,
                                if (Patterns.WEB_URL.matcher(result.url).matches()) DownloadType.image else DownloadType.command
                            )[position].toString())
                    }
                    fragmentAdapter.updateWhenSwitching(viewPager2.currentItem)
                }
                updateDownloadLabel()
            }
        })

        viewPager2.setPageTransformer(BackgroundToForegroundPageTransformer())

        // YTindir: a choice in the quick format list opens the tab it belongs to (audio or video)
        val formatViewModel = ViewModelProvider(requireActivity())[FormatViewModel::class.java]
        formatViewModel.quickPick.value = null
        formatViewModel.quickTabSwitch.value = null
        lifecycleScope.launch {
            formatViewModel.quickTabSwitch.collect { pickedType ->
                if (pickedType == null) return@collect
                formatViewModel.quickTabSwitch.value = null
                val position = if (pickedType == DownloadType.audio) 0 else 1
                // both the tab and the page: the download button takes the selected tab's item
                if (tabLayout.selectedTabPosition != position) tabLayout.selectTab(tabLayout.getTabAt(position))
                if (viewPager2.currentItem != position) viewPager2.setCurrentItem(position, false)
            }
        }

        val shownFields = sharedPreferences.getStringSet("modify_download_card", requireContext().resources.getStringArray(R.array.modify_download_card_values).toSet())!!.toList()

        val scheduleBtn = view.findViewById<MaterialButton>(R.id.bottomsheet_schedule_button)
        // YTindir: Schedule is back next to Download on the glass card (unless it's hidden in the card's settings)
        scheduleBtn.visibility = if (shownFields.contains("schedule")) View.VISIBLE else View.GONE
        val download = view.findViewById<Button>(R.id.bottomsheet_download_button)
        // YTindir: the size of the chosen format on the Download button ("Download · 412 MB")
        formatViewModel.selectedSizes.value = emptyMap()
        lifecycleScope.launch {
            formatViewModel.selectedSizes.collect { updateDownloadLabel() }
        }


        scheduleBtn.setOnClickListener{
            UiUtil.showDatePicker(fragmentManager, sharedPreferences) {
                lifecycleScope.launch {
                    resultViewModel.cancelUpdateItemData()
                    resultViewModel.cancelUpdateFormatsItemData()
                }

                scheduleBtn.isEnabled = false
                download.isEnabled = false
                val item: DownloadItem = getDownloadItem()
                item.status = DownloadRepository.Status.Scheduled.toString()
                item.downloadStartTime = it.timeInMillis
                if (item.videoPreferences.alsoDownloadAsAudio){
                    val itemsToQueue = mutableListOf<DownloadItem>()
                    itemsToQueue.add(item)

                    getAlsoAudioDownloadItem(finished = { audioDownloadItem ->
                        audioDownloadItem.downloadStartTime = it.timeInMillis
                        audioDownloadItem.status = DownloadRepository.Status.Scheduled.toString()
                        itemsToQueue.add(audioDownloadItem)

                        lifecycleScope.launch {
                            val result = withContext(Dispatchers.IO){
                                downloadViewModel.queueDownloads(itemsToQueue, ignoreDuplicates)
                            }

                            if (result.message.isNotBlank()){
                                Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                            }

                            withContext(Dispatchers.Main){
                                handleDuplicatesAndDismiss(result.duplicateDownloadIDs)
                            }
                        }
                    })
                }else{
                    lifecycleScope.launch {
                        val result = withContext(Dispatchers.IO){
                            downloadViewModel.queueDownloads(listOf(item), ignoreDuplicates)
                        }

                        if (result.message.isNotBlank()){
                            Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                        }

                        withContext(Dispatchers.Main){
                            handleDuplicatesAndDismiss(result.duplicateDownloadIDs)
                        }
                    }
                }

            }
        }
        download!!.setOnClickListener {
            lifecycleScope.launch {
                resultViewModel.cancelUpdateItemData()
                resultViewModel.cancelUpdateFormatsItemData()
                scheduleBtn.isEnabled = false
                download.isEnabled = false
                val item: DownloadItem = getDownloadItem()
                if (item.videoPreferences.alsoDownloadAsAudio){
                    val itemsToQueue = mutableListOf<DownloadItem>()
                    itemsToQueue.add(item)

                    getAlsoAudioDownloadItem(finished = {
                        itemsToQueue.add(it)

                        lifecycleScope.launch {
                            val result = withContext(Dispatchers.IO) {
                                downloadViewModel.queueDownloads(itemsToQueue, ignoreDuplicates)
                            }
                            withContext(Dispatchers.Main){
                                handleDuplicatesAndDismiss(result.duplicateDownloadIDs)
                            }
                        }
                    })
                }else{
                    val result = withContext(Dispatchers.IO) {
                        downloadViewModel.queueDownloads(listOf(item), ignoreDuplicates)
                    }
                    handleDuplicatesAndDismiss(result.duplicateDownloadIDs)
                }
            }
        }

        // YTindir: Download in the quick list: once the card took the choice (its tab and its format),
        // the download starts as if the card's own Download button was tapped
        formatViewModel.quickDownload.value = false
        lifecycleScope.launch {
            formatViewModel.quickDownload.collect { requested ->
                if (!requested) return@collect
                formatViewModel.quickDownload.value = false
                val applied = withTimeoutOrNull(5000) {
                    formatViewModel.quickTabSwitch.first { it == null }
                    formatViewModel.quickPick.first { it == null }
                    // (first() gives back the null it waited for, so the block's own value tells it finished)
                    true
                } == true
                if (applied && isAdded && download.isEnabled) download.performClick()
            }
        }

        download.setOnLongClickListener {
            val dd = MaterialAlertDialogBuilder(requireContext())
            dd.setTitle(getString(R.string.save_for_later))
            dd.setNegativeButton(getString(R.string.cancel)) { dialogInterface: DialogInterface, _: Int -> dialogInterface.cancel() }
            dd.setPositiveButton(getString(R.string.ok)) { _: DialogInterface?, _: Int ->
                lifecycleScope.launch(Dispatchers.IO){
                    downloadViewModel.putToSaved(getDownloadItem())
                    dismiss()
                }
            }
            dd.show()
            true
        }

        val link = view.findViewById<Button>(R.id.bottom_sheet_link)
        link.visibility = if(shownFields.contains("url")){
            View.VISIBLE
        }else{
            View.GONE
        }

        if (Patterns.WEB_URL.matcher(result.url).matches()){
            // YTindir: a round button at the top of the card: the link in its tooltip
            TooltipCompat.setTooltipText(link, result.url)
            link.setOnClickListener{
                UiUtil.openLinkIntent(requireContext(), result.url)
            }
            link.setOnLongClickListener{
                UiUtil.copyLinkToClipBoard(requireContext(), result.url)
                true
            }

            //if auto-update after the card is open is off
            if (result.title.isEmpty() && currentDownloadItem == null && sharedPreferences.getBoolean("quick_download", false)) {
                (updateItem.parent as LinearLayout).visibility = View.VISIBLE
                updateItem.setOnClickListener {
                    (updateItem.parent as LinearLayout).visibility = View.GONE
                    initUpdateData()
                }
            }else{
                (updateItem.parent as LinearLayout).visibility = View.GONE
            }

        }else{
            link.visibility = View.GONE
            (updateItem.parent as LinearLayout).visibility = View.GONE
        }

        val incognitoBtn = view.findViewById<MaterialButton>(R.id.bottomsheet_incognito)
        paintIncognito(incognitoBtn)
        incognitoBtn.setOnClickListener {
            incognito = !incognito
            paintIncognito(incognitoBtn)
            fragmentAdapter.isIncognito = incognito
            val onOff = if (incognito) getString(R.string.ok) else getString(R.string.disabled)
            Snackbar.make(incognitoBtn, "${getString(R.string.incognito)}: $onOff", Snackbar.LENGTH_SHORT).show()
        }


        //update in the background if there is no data
        if (!disableUpdateData) {
            if(result.title.isEmpty() && currentDownloadItem == null && !sharedPreferences.getBoolean("quick_download", false) && type != DownloadType.command){
                initUpdateData()
            }else {
                val usingGenericFormatsOrEmpty = result.formats.isEmpty() || result.formats.any { it.format_note.contains("ytdlnisgeneric") }
                if (usingGenericFormatsOrEmpty && sharedPreferences.getBoolean("update_formats", false) && !sharedPreferences.getBoolean("quick_download", false)){
                    initUpdateFormats(result)
                }
            }
        }

        lifecycleScope.launch {
            resultViewModel.uiState.collectLatest { res ->
                // YTindir: a post with only pictures (or a page yt-dlp can't read) is no error for the
                // Image tab: go there instead of showing yt-dlp's "no video" error
                if (res.errorMessage != null && imageTabAvailable && (noVideoError.containsMatchIn(res.errorMessage!!) ||
                        (blockedPostError.containsMatchIn(res.errorMessage!!) &&
                            (SiteImages.isInstagramPost(result.url) || SiteImages.isReddit(result.url))))) {
                    kotlin.runCatching {
                        if (tabLayout.selectedTabPosition != 2) tabLayout.selectTab(tabLayout.getTabAt(2))
                        if (viewPager2.currentItem != 2) viewPager2.setCurrentItem(2, false)
                    }
                    resultViewModel.uiState.update {it.copy(errorMessage  = null) }
                } else if (res.errorMessage != null){
                    kotlin.runCatching {
                        UiUtil.handleNoResults(requireActivity(), res.errorMessage!!,
                            url = result.url,
                            continueAnyway =  true,
                            continued = {},
                            cookieFetch = {
                                val myIntent = Intent(requireContext(), WebViewActivity::class.java)
                                myIntent.putExtra("url", "https://${URL(result.url).host}")
                                cookiesFetchedResultLauncher.launch(myIntent)
                            },
                            closed = {
                                dismiss()
                            },
                            retry = {
                                initUpdateData()
                            }
                        )
                    }

                    resultViewModel.uiState.update {it.copy(errorMessage  = null) }
                }
            }
        }

        lifecycleScope.launch {
            resultViewModel.updatingData.collectLatest {
                kotlin.runCatching {
                    if (it){
                        title.visibility = View.GONE
                        subtitle.visibility = View.GONE
                        shimmerLoading.visibility = View.VISIBLE
                        shimmerLoadingSubtitle.visibility = View.VISIBLE
                        shimmerLoading.startShimmer()
                        shimmerLoadingSubtitle.startShimmer()
                        (updateItem.parent as LinearLayout).visibility = View.GONE
                    }else{
                        title.visibility = View.VISIBLE
                        subtitle.isVisible = subtitle.text.isNotBlank()
                        shimmerLoading.visibility = View.GONE
                        shimmerLoadingSubtitle.visibility = View.GONE
                        shimmerLoading.stopShimmer()
                        shimmerLoadingSubtitle.stopShimmer()
                    }
                }
            }
        }

        lifecycleScope.launch {
            resultViewModel.updatingFormats.collectLatest {
                kotlin.runCatching {
                    if (it){
                        delay(500)
                        runCatching {
                            (fragmentAdapter.fragments[0] as DownloadAudioFragment).apply {
                                view?.findViewById<LinearProgressIndicator>(R.id.quality_loading)?.apply {
                                    isVisible = true
                                    isClickable = true
                                    setOnClickListener {
                                        lifecycleScope.launch {
                                            resultViewModel.cancelUpdateFormatsItemData()
                                        }
                                    }
                                }
                            }
                        }
                        runCatching {
                            (fragmentAdapter.fragments[1] as DownloadVideoFragment).apply {
                                view?.findViewById<LinearProgressIndicator>(R.id.quality_loading)?.apply {
                                    isVisible = true
                                    isClickable = true
                                    setOnClickListener {
                                        lifecycleScope.launch {
                                            resultViewModel.cancelUpdateFormatsItemData()
                                        }
                                    }
                                }
                            }
                        }
                    }else{
                        runCatching {
                            (fragmentAdapter.fragments[0] as DownloadAudioFragment).apply {
                                view?.findViewById<LinearProgressIndicator>(R.id.quality_loading)?.apply {
                                    isVisible = false
                                    isClickable = false
                                }
                            }
                        }
                        runCatching {
                            (fragmentAdapter.fragments[1] as DownloadVideoFragment).apply {
                                view?.findViewById<LinearProgressIndicator>(R.id.quality_loading)?.apply {
                                    isVisible = false
                                    isClickable = false
                                }
                            }
                        }
                    }
                }
            }
        }

        lifecycleScope.launch {
            resultViewModel.updateResultData.collectLatest { result ->
                if (result == null) return@collectLatest
                kotlin.runCatching {
                    lifecycleScope.launch(Dispatchers.Main) {
                        if (result.size == 1 && result[0] != null) {
                            val res = result[0]!!
                            fragmentAdapter.setResultItem(res)
                            bindHeader(res.title, res.author, res)

                            title.visibility = View.VISIBLE
                            subtitle.isVisible = subtitle.text.isNotBlank()
                            shimmerLoading.visibility = View.GONE
                            shimmerLoadingSubtitle.visibility = View.GONE
                            shimmerLoading.stopShimmer()
                            shimmerLoadingSubtitle.stopShimmer()

                            val usingGenericFormatsOrEmpty = res.formats.isEmpty() || res.formats.any { it.format_note.contains("ytdlnisgeneric") }
                            downloadCardViewModel.setResultItem(res)
                            if (usingGenericFormatsOrEmpty && sharedPreferences.getBoolean("update_formats", false)){
                                initUpdateFormats(res)
                            }

                        }else if (result.size > 1) {
                            //open multi download card instead
                            if (activity is ShareActivity){
                                findNavController().navigate(R.id.action_downloadBottomSheetDialog_to_selectPlaylistItemsDialog, bundleOf(
                                    Pair("resultIDs", result.map { it!!.id }.toLongArray()),
                                ))
                            }else{
                                dismiss()
                            }
                        }

                        resultViewModel.updateResultData.emit(null)
                    }

                }
            }
        }

        lifecycleScope.launch {
            launch{
                downloadViewModel.alreadyExistsUiState.collectLatest { res ->
                    if (res.isNotEmpty() && activity is ShareActivity){
                        withContext(Dispatchers.Main){
                            val bundle = bundleOf(
                                Pair("duplicates", ArrayList(res))
                            )
                            delay(500)
                            findNavController().navigate(R.id.action_downloadBottomSheetDialog_to_downloadsAlreadyExistDialog2, bundle)
                        }
                        downloadViewModel.alreadyExistsUiState.value = mutableListOf()
                    }
                }
            }
        }

        lifecycleScope.launch {
            resultViewModel.updateFormatsResultData.collectLatest { formats ->
                if (formats == null) return@collectLatest
                kotlin.runCatching {
                    isAudioOnly = formats.isNotEmpty() && formats.none { !it.format_note.contains("audio") }
                    if (isAudioOnly){
                        (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(1)?.isClickable = true
                        (tabLayout.getChildAt(0) as? ViewGroup)?.getChildAt(1)?.alpha = 0.3f
                        Toast.makeText(context, getString(R.string.audio_only_item), Toast.LENGTH_SHORT).show()
                        tabLayout.getTabAt(0)!!.select()
                        viewPager2.setCurrentItem(0, false)
                    }

                    lifecycleScope.launch {
                        withContext(Dispatchers.Main){
                            runCatching {
                                val f1 = fragmentAdapter.fragments[0] as DownloadAudioFragment
                                val resultItem = downloadViewModel.createResultItemFromDownload(f1.downloadItem)
                                resultItem.formats = formats
                                fragmentAdapter.setResultItem(resultItem)
                                f1.view?.findViewById<LinearProgressIndicator>(R.id.quality_loading)?.visibility = View.GONE
                            }
                            runCatching {
                                val f1 = fragmentAdapter.fragments[1] as DownloadVideoFragment
                                val resultItem = downloadViewModel.createResultItemFromDownload(f1.downloadItem)
                                resultItem.formats = formats
                                fragmentAdapter.setResultItem(resultItem)
                                f1.view?.findViewById<LinearProgressIndicator>(R.id.quality_loading)?.visibility = View.GONE
                            }
                        }

                        if (formats.isNotEmpty()){
                            result.formats = formats
                        }
                        resultViewModel.updateFormatsResultData.emit(null)
                    }
                }
            }
        }
    }

    private var cookiesFetchedResultLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            sharedPreferences.edit().putBoolean("use_cookies", true).apply()
            updateItem.isVisible = true
            initUpdateData()
        }
    }

    // yt-dlp's errors for a post or page without a video
    private val noVideoError = Regex(
        "No video formats found|No video could be found|There is no video|No media found|Unsupported URL",
        RegexOption.IGNORE_CASE
    )

    // yt-dlp's errors when Instagram or Reddit won't give it the post without a login: the Image
    // tab reads the post its own way (its pages as the phone's browser gets them)
    private val blockedPostError = Regex(
        "Failed to parse JSON|Account authentication is required|403: Blocked|unable to access the Reddit API",
        RegexOption.IGNORE_CASE
    )

    /**
     * YTindir: the top of the glass card: the video's cover (with its length) and the same cover blurred
     * behind the card, the title and "channel · site"
     */
    private fun bindHeader(titleText: String, author: String, res: ResultItem) {
        headerResult = res
        title.text = titleText.ifBlank { res.url }
        val site = runCatching { java.net.URI(res.url).host?.removePrefix("www.")?.removePrefix("m.") }.getOrNull()
        val meta = listOfNotNull(author.takeIf { it.isNotBlank() }, site?.takeIf { it.isNotBlank() }).joinToString(" · ")
        subtitle.text = meta
        subtitle.isVisible = meta.isNotBlank() && !resultViewModel.updatingData.value

        val card = view.findViewById<View>(R.id.download_thumb_card)
        val thumb = res.thumb
        if (thumb.isBlank()) {
            card.isVisible = false
        } else {
            card.isVisible = true
            val image = view.findViewById<ImageView>(R.id.download_thumb)
            if (image.tag != thumb) {
                image.tag = thumb
                Picasso.get().load(thumb).fit().centerCrop().into(image)
            }
            view.findViewById<TextView>(R.id.download_thumb_duration).apply {
                val duration = res.duration.takeUnless { it.isBlank() || it == "-1" || it == "0:00" }
                text = duration
                isVisible = duration != null
            }
        }
        FloatingNavUtil.loadGlassAmbient(view.findViewById(R.id.download_ambient), thumb)
    }

    /** YTindir: the title and author, edited in a dialog from the card's title, for every tab */
    private fun editTitleAuthor() {
        val item = runCatching { getDownloadItem() }.getOrNull() ?: return
        val editView = layoutInflater.inflate(R.layout.dialog_title_author, null)
        val titleField = editView.findViewById<TextInputLayout>(R.id.edit_title)
        val authorField = editView.findViewById<TextInputLayout>(R.id.edit_author)
        titleField.editText?.setText(item.title)
        authorField.editText?.setText(item.author)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.download_card_title_author)
            .setView(editView)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                val t = titleField.editText?.text?.toString()?.trim().orEmpty().ifBlank { item.title }
                val a = authorField.editText?.text?.toString()?.trim().orEmpty()
                fragmentAdapter.fragments.forEach { f -> runCatching { (f as GUISync).updateTitleAuthor(t, a) } }
                // (a tab not opened yet takes them from the link's data)
                headerResult?.let { it.title = t; it.author = a }
                result.title = t
                result.author = a
                bindHeader(t, a, headerResult ?: result)
            }
            .show()
    }

    /** YTindir: incognito on: a green button */
    private fun paintIncognito(button: MaterialButton) {
        val context = button.context
        val bg = if (incognito) R.color.ytindir_green else R.color.glass_fill
        val fg = if (incognito) R.color.ytindir_dark else R.color.glass_text
        button.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bg))
        button.iconTint = ColorStateList.valueOf(ContextCompat.getColor(context, fg))
        button.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(context, if (incognito) R.color.ytindir_green else R.color.glass_stroke))
    }

    /** YTindir: "Download · 412 MB" when the size of the tab's choice is known */
    private fun updateDownloadLabel() {
        if (!this::viewPager2.isInitialized) return
        val download = view.findViewById<Button>(R.id.bottomsheet_download_button) ?: return
        val type = when (viewPager2.currentItem) {
            0 -> DownloadType.audio
            1 -> DownloadType.video
            else -> null
        }
        val formatViewModel = ViewModelProvider(requireActivity())[FormatViewModel::class.java]
        val size = type?.let { formatViewModel.selectedSizes.value[it] } ?: 0L
        val label = GlassCard.sizeLabel(size)
        download.text = if (label != null) "${getString(R.string.download)} · $label" else getString(R.string.download)
    }

    private fun getDownloadItem(selectedTabPosition: Int = tabLayout.selectedTabPosition) : DownloadItem {
        return fragmentAdapter.getDownloadItem(selectedTabPosition)
    }

    private fun getAlsoAudioDownloadItem(finished: (it: DownloadItem) -> Unit) {
        try {
            val ff = fragmentAdapter.fragments[0] as DownloadAudioFragment
            getDownloadItem(1).videoPreferences.audioFormatIDs.apply {
                if (this.isNotEmpty()) {
                    ff.updateSelectedAudioFormat(this.first())
                }
            }
            finished(ff.downloadItem)
        }catch (e: Exception){
            val fragmentLifecycleCallback = object:
                FragmentManager.FragmentLifecycleCallbacks() {

                override fun onFragmentStarted(fm: FragmentManager, f: Fragment) {
                    fragmentManager?.unregisterFragmentLifecycleCallbacks(this)
                    val ff = (f as DownloadAudioFragment)
                    ff.requireView().post {
                        ff.updateSelectedAudioFormat(getDownloadItem(1).videoPreferences.audioFormatIDs.first())
                        finished(ff.downloadItem)
                    }
                    super.onFragmentStarted(fm, f)
                }


            }

            fragmentManager?.registerFragmentLifecycleCallbacks(fragmentLifecycleCallback, true)
            viewPager2.setCurrentItem(0, true)
        }
    }

    private fun initUpdateData() {
        kotlin.runCatching {
            if (result.url.isBlank()) {
                dismiss()
                return
            }
            if (resultViewModel.updatingData.value) return

            lifecycleScope.launch(Dispatchers.IO) {
                resultViewModel.updateItemData(result)
            }
        }
    }

    private fun initUpdateFormats(res: ResultItem){
        kotlin.runCatching {
            if (resultViewModel.updatingFormats.value) return
            CoroutineScope(SupervisorJob()).launch(Dispatchers.IO) {
                resultViewModel.updateFormatItemData(res)
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        lifecycleScope.launch {
            resultViewModel.cancelUpdateItemData()
            resultViewModel.cancelUpdateFormatsItemData()
            super.onDismiss(dialog)
        }
    }

    private fun handleDuplicatesAndDismiss(res: List<DownloadViewModel.AlreadyExistsIDs>) {
        if (activity is ShareActivity && res.isNotEmpty()) {
            //let the lifecycle listener handle it
        }else{
            dismiss()
        }
    }
}

