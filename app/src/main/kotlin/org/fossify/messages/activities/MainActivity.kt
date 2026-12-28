package org.fossify.messages.activities

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.database.ContentObserver
import android.graphics.drawable.Icon
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import android.text.TextUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.commons.extensions.*
import org.fossify.commons.helpers.*
import org.fossify.commons.models.Release
import org.fossify.messages.BuildConfig
import org.fossify.messages.R
import org.fossify.messages.extensions.*
import org.fossify.messages.helpers.*
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Events
import org.fossify.messages.models.Reminder
import org.fossify.messages.models.Message
import org.fossify.messages.models.SearchResult
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.ArrayList
import java.util.Date
import java.util.Locale

class MainActivity : SimpleActivity() {
    override var isSearchBarEnabled = true
    
    private val MAKE_DEFAULT_APP_REQUEST = 1

    enum class Tab {
        PERSONAL, FINANCIAL, OTHERS, REMINDERS
    }

    enum class ConversationFilter {
        ALL, UNREAD, FAVOURITES, GROUP
    }

    private var allLoadedConversations = ArrayList<Conversation>()
    private val conversationsStateList = mutableStateListOf<Conversation>()
    private var isProgressLoading = mutableStateOf(false)
    private var lastSearchedText = mutableStateOf("")
    private val searchResultsStateList = mutableStateListOf<SearchResult>()
    private var isSearchOpen = mutableStateOf(false)
    private val selectedThreadIds = mutableStateListOf<Long>()
    private val avatarRefreshKey = mutableIntStateOf(0)
    private val remindersRefreshTrigger = mutableIntStateOf(0)
    private val contactsHandler = Handler(Looper.getMainLooper())
    private var isActivityResumed = false
    @Volatile
    private var contactsDirty = false
    private var contactsObserverRegistered = false
    private val refreshContactsRunnable = Runnable {
        if (isActivityResumed) {
            refreshContactsAndAvatars()
        } else {
            contactsDirty = true
        }
    }
    private val contactsObserver = object : ContentObserver(contactsHandler) {
        override fun onChange(selfChange: Boolean) {
            contactsHandler.removeCallbacks(refreshContactsRunnable)
            if (isActivityResumed) {
                contactsHandler.postDelayed(refreshContactsRunnable, 200L)
            } else {
                contactsDirty = true
            }
        }
    }

    private var storedTextColor = 0
    private var storedFontSize = 0
    private var bus: EventBus? = null

    @SuppressLint("InlinedApi")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MessagesTheme {
                MainScreen()
            }
        }

        checkAndDeleteOldRecycleBinMessages()
        clearAllMessagesIfNeeded {
            loadMessages()
        }
        registerContactsObserverIfNeeded()
    }

    private fun registerContactsObserverIfNeeded() {
        if (!contactsObserverRegistered && hasPermission(PERMISSION_READ_CONTACTS)) {
            try {
                contentResolver.registerContentObserver(
                    ContactsContract.AUTHORITY_URI,
                    true,
                    contactsObserver,
                )
                contactsObserverRegistered = true
            } catch (_: SecurityException) {
                // Permission revoked between check and registration
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed = true
        checkShortcut()
        bus = EventBus.getDefault()
        try {
            bus!!.register(this)
        } catch (_: Exception) {}
        registerContactsObserverIfNeeded()
        if (contactsDirty && hasPermission(PERMISSION_READ_CONTACTS)) {
            refreshContactsAndAvatars()
        }
        if (isSearchOpen.value && lastSearchedText.value.length >= 2) {
            searchTextChanged(lastSearchedText.value)
        }
        remindersRefreshTrigger.intValue++
    }

    private fun refreshContactsAndAvatars() {
        if (!isFinishing && !isDestroyed && hasPermission(PERMISSION_READ_CONTACTS)) {
            contactsDirty = false
            MessagingCache.namePhoto.evictAll()
            avatarRefreshKey.intValue++
            if (allLoadedConversations.isNotEmpty()) {
                getNewConversations(ArrayList(allLoadedConversations))
            }
            if (isSearchOpen.value && lastSearchedText.value.length >= 2) {
                searchTextChanged(lastSearchedText.value)
            }
        }
    }

    override fun onPause() {
        isActivityResumed = false
        super.onPause()
        storeStateVariables()
    }

    override fun onDestroy() {
        contactsHandler.removeCallbacks(refreshContactsRunnable)
        super.onDestroy()
        bus?.unregister(this)
        if (contactsObserverRegistered) {
            contentResolver.unregisterContentObserver(contactsObserver)
            contactsObserverRegistered = false
        }
    }

    @Deprecated("Deprecated in Java")
    @SuppressLint("GestureBackNavigation")
    override fun onBackPressed() {
        if (selectedThreadIds.isNotEmpty()) {
            selectedThreadIds.clear()
        } else if (isSearchOpen.value) {
            isSearchOpen.value = false
            lastSearchedText.value = ""
        } else {
            super.onBackPressed()
        }
    }

    private fun storeStateVariables() {
        storedTextColor = getProperTextColor()
        storedFontSize = config.fontSize
    }

    private fun loadMessages() {
        if (isQPlus()) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager!!.isRoleAvailable(RoleManager.ROLE_SMS)) {
                if (roleManager.isRoleHeld(RoleManager.ROLE_SMS)) {
                    askPermissions()
                } else {
                    val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
                    startActivityForResult(intent, MAKE_DEFAULT_APP_REQUEST)
                }
            } else {
                toast(org.fossify.commons.R.string.unknown_error_occurred)
                finish()
            }
        } else {
            if (Telephony.Sms.getDefaultSmsPackage(this) == packageName) {
                askPermissions()
            } else {
                val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                intent.putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
                startActivityForResult(intent, MAKE_DEFAULT_APP_REQUEST)
            }
        }
    }

    private fun askPermissions() {
        handlePermission(PERMISSION_READ_SMS) {
            if (it) {
                handlePermission(PERMISSION_SEND_SMS) {
                    if (it) {
                        handlePermission(PERMISSION_READ_CONTACTS) {
                            handleNotificationPermission { granted ->
                                if (!granted) {
                                    PermissionRequiredDialog(
                                        activity = this,
                                        textId = org.fossify.commons.R.string.allow_notifications_incoming_messages,
                                        positiveActionCallback = { openNotificationSettings() })
                                }
                            }

                            if (isTiramisuPlus()) {
                                val alarmManager = getSystemService(AlarmManager::class.java)
                                if (!alarmManager.canScheduleExactAlarms()) {
                                    val intent = Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                    startActivity(intent)
                                }
                            }

                            initMessenger()
                        }
                    } else {
                        finish()
                    }
                }
            } else {
                finish()
            }
        }
    }

    private fun initMessenger() {
        checkWhatsNewDialog()
        storeStateVariables()
        getCachedConversations()
    }

    private fun getCachedConversations() {
        ensureBackgroundThread {
            val conversations = try {
                conversationsDB.getNonArchived().toMutableList() as ArrayList<Conversation>
            } catch (_: Exception) {
                ArrayList()
            }

            val archived = try {
                conversationsDB.getAllArchived()
            } catch (_: Exception) {
                listOf()
            }

            runOnUiThread {
                setupConversations(conversations, cached = true)
            }
            getNewConversations(
                (conversations + archived).toMutableList() as ArrayList<Conversation>
            )
            conversations.forEach {
                clearExpiredScheduledMessages(it.threadId)
            }
        }
    }

    private fun getNewConversations(cachedConversations: ArrayList<Conversation>) {
        ensureBackgroundThread {
            val privateCursor = getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
            val privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)
            val conversations = getConversations(privateContacts = privateContacts)

            conversations.forEach { clonedConversation ->
                val threadIds = cachedConversations.map { it.threadId }
                if (!threadIds.contains(clonedConversation.threadId)) {
                    conversationsDB.insertOrUpdate(clonedConversation)
                    cachedConversations.add(clonedConversation)
                }
            }

            cachedConversations.forEach { cachedConversation ->
                val threadId = cachedConversation.threadId

                val isTemporaryThread = cachedConversation.isScheduled
                val isConversationDeleted = !conversations.map { it.threadId }.contains(threadId)
                if (isConversationDeleted && !isTemporaryThread) {
                    conversationsDB.deleteThreadId(threadId)
                }

                val newConversation =
                    conversations.find { it.phoneNumber == cachedConversation.phoneNumber }
                if (isTemporaryThread && newConversation != null) {
                    conversationsDB.deleteThreadId(threadId)
                    messagesDB.getScheduledThreadMessages(threadId)
                        .forEach { message ->
                            messagesDB.insertOrUpdate(
                                message.copy(threadId = newConversation.threadId)
                            )
                        }
                    insertOrUpdateConversation(newConversation, cachedConversation)
                }
            }

            cachedConversations.forEach { cachedConv ->
                val conv = conversations.find {
                    it.threadId == cachedConv.threadId && !Conversation.areContentsTheSame(
                        old = cachedConv, new = it
                    )
                }
                if (conv != null) {
                    insertOrUpdateConversation(conv)
                }
            }

            val allConversations = conversationsDB.getNonArchived() as ArrayList<Conversation>
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    setupConversations(allConversations)
                }
            }

            if (config.appRunCount == 1) {
                conversations.map { it.threadId }.forEach { threadId ->
                    val messages = getMessages(threadId, includeScheduledMessages = false)
                    messages.chunked(30).forEach { currentMessages ->
                        messagesDB.insertMessages(*currentMessages.toTypedArray())
                    }
                }
            }
        }
    }

    private fun setupConversations(
        conversations: ArrayList<Conversation>,
        cached: Boolean = false,
    ) {
        allLoadedConversations = conversations
        runOnUiThread {
            conversationsStateList.clear()
            conversationsStateList.addAll(conversations)
            
            if (cached && config.appRunCount == 1) {
                isProgressLoading.value = conversations.isEmpty()
            } else {
                isProgressLoading.value = false
            }
        }
    }

    private fun searchTextChanged(text: String) {
        lastSearchedText.value = text
        if (text.length >= 2) {
            ensureBackgroundThread {
                val searchQuery = "%$text%"
                val messages = messagesDB.getMessagesWithText(searchQuery)
                val conversations = conversationsDB.getConversationsWithText(searchQuery)
                if (text == lastSearchedText.value) {
                    showSearchResults(messages, conversations, text)
                }
            }
        } else {
            runOnUiThread {
                searchResultsStateList.clear()
            }
        }
    }

    private fun showSearchResults(
        messages: List<Message>,
        conversations: List<Conversation>,
        searchedText: String,
    ) {
        val searchResults = ArrayList<SearchResult>()
        conversations.forEach { conversation ->
            val date = (conversation.date * 1000L).formatDateOrTime(
                context = this,
                hideTimeOnOtherDays = true,
                showCurrentYear = true
            )

            val searchResult = SearchResult(
                messageId = -1,
                title = conversation.title,
                snippet = conversation.phoneNumber,
                date = date,
                threadId = conversation.threadId,
                photoUri = conversation.photoUri
            )
            searchResults.add(searchResult)
        }

        messages.sortedByDescending { it.id }.forEach { message ->
            var recipient = message.senderName
            if (recipient.isEmpty() && message.participants.isNotEmpty()) {
                val participantNames = message.participants.map { it.name }
                recipient = TextUtils.join(", ", participantNames)
            }

            val date = (message.date * 1000L).formatDateOrTime(
                context = this,
                hideTimeOnOtherDays = true,
                showCurrentYear = true
            )

            val searchResult = SearchResult(
                messageId = message.id,
                title = recipient,
                snippet = message.body,
                date = date,
                threadId = message.threadId,
                photoUri = message.senderPhotoUri
            )
            searchResults.add(searchResult)
        }

        runOnUiThread {
            searchResultsStateList.clear()
            searchResultsStateList.addAll(searchResults)
        }
    }

    private fun handleConversationClick(conversation: Conversation) {
        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, conversation.threadId)
            putExtra(THREAD_TITLE, conversation.title)
            startActivity(this)
        }
    }

    private fun launchNewConversation() {
        Intent(this, NewConversationActivity::class.java).apply {
            startActivity(this)
        }
    }

    private fun launchRecycleBin() {
        startActivity(Intent(applicationContext, RecycleBinConversationsActivity::class.java))
    }

    private fun launchArchivedConversations() {
        startActivity(Intent(applicationContext, ArchivedConversationsActivity::class.java))
    }

    private fun launchSettings() {
        startActivity(Intent(applicationContext, SettingsActivity::class.java))
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun refreshConversations(@Suppress("unused") event: Events.RefreshConversations) {
        initMessenger()
        remindersRefreshTrigger.intValue++
        if (isSearchOpen.value && lastSearchedText.value.length >= 2) {
            searchTextChanged(lastSearchedText.value)
        }
    }

    private fun checkWhatsNewDialog() {
        arrayListOf<Release>().apply {
            checkWhatsNew(this, BuildConfig.VERSION_CODE)
        }
    }

    private fun isConversationUnread(conversation: Conversation): Boolean =
        !conversation.read && conversation.unreadCount > 0

    private fun isFinancial(conversation: Conversation): Boolean {
        val text = (conversation.snippet + " " + conversation.title).lowercase()
        val financialKeywords = listOf(
            "bank", "account", "txn", "transaction", "debit", "credit", "otp", 
            "spent", "withdraw", "rs.", "inr", "paytm", "gpay", "card", "payment"
        )
        return financialKeywords.any { text.contains(it) }
    }

    private fun isPersonal(conversation: Conversation): Boolean {
        if (isFinancial(conversation)) return false
        
        val number = conversation.phoneNumber.trim()
        if (number.isEmpty()) return false
        
        if (conversation.title != conversation.phoneNumber) {
            return true
        }
        
        val digitsAndSymbols = number.filter { it.isDigit() || it == '+' || it == '-' || it == '(' || it == ')' || it.isWhitespace() }
        if (digitsAndSymbols.length != number.length) {
            return false
        }
        
        val digitCount = number.filter { it.isDigit() }.length
        if (digitCount < 7) {
            return false
        }
        
        return true
    }

    @SuppressLint("NewApi")
    private fun checkShortcut() {
        val appIconColor = config.appIconColor
        if (config.lastHandledShortcutColor != appIconColor) {
            val newConversation = getCreateNewContactShortcut(appIconColor)

            val manager = getSystemService(ShortcutManager::class.java)
            try {
                manager.dynamicShortcuts = listOf(newConversation)
                config.lastHandledShortcutColor = appIconColor
            } catch (_: Exception) {}
        }
    }

    @SuppressLint("NewApi")
    private fun getCreateNewContactShortcut(appIconColor: Int): ShortcutInfo {
        val newEvent = getString(R.string.new_conversation)
        val drawable =
            ContextCompat.getDrawable(this, org.fossify.commons.R.drawable.shortcut_plus)

        (drawable as LayerDrawable).findDrawableByLayerId(
            org.fossify.commons.R.id.shortcut_plus_background
        ).applyColorFilter(appIconColor)

        val bmp = drawable.convertToBitmap()

        val intent = Intent(this, NewConversationActivity::class.java)
        intent.action = Intent.ACTION_VIEW
        return ShortcutInfo.Builder(this, "new_conversation")
            .setShortLabel(newEvent)
            .setLongLabel(newEvent)
            .setIcon(Icon.createWithBitmap(bmp))
            .setIntent(intent)
            .setRank(0)
            .build()
    }

    // -------------------------------------------------------------
    // Compose User Interface Implementation (Jetpack Compose M3)
    // -------------------------------------------------------------

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MainScreen() {
        val coroutineScope = rememberCoroutineScope()
        val pagerState = rememberPagerState(initialPage = Tab.PERSONAL.ordinal) {
            Tab.entries.size
        }
        val currentTab by remember {
            derivedStateOf { Tab.entries[pagerState.targetPage] }
        }
        val personalListState = rememberLazyListState()
        val financialListState = rememberLazyListState()
        val othersListState = rememberLazyListState()
        val remindersListState = rememberLazyListState()
        val navigateToTab: (Tab) -> Unit = { tab ->
            if (selectedThreadIds.isEmpty() &&
                (pagerState.targetPage != tab.ordinal || pagerState.isScrollInProgress)
            ) {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(tab.ordinal)
                }
            }
        }

        var currentFilter by rememberSaveable { mutableStateOf(ConversationFilter.ALL) }
        var isMenuSheetOpen by remember { mutableStateOf(false) }
        var isAboutDialogOpen by remember { mutableStateOf(false) }
        var isAddReminderDialogOpen by remember { mutableStateOf(false) }
        val remindersStateList = remember { mutableStateListOf<Reminder>() }
        var remindersLoaded by remember { mutableStateOf(false) }
        var lastLoadedRemindersTrigger by remember { mutableIntStateOf(-1) }

        LaunchedEffect(pagerState.settledPage) {
            if (pagerState.settledPage != Tab.PERSONAL.ordinal &&
                (currentFilter == ConversationFilter.FAVOURITES || currentFilter == ConversationFilter.GROUP)
            ) {
                currentFilter = ConversationFilter.ALL
            }
        }

        LaunchedEffect(pagerState.settledPage, remindersRefreshTrigger.intValue) {
            val shouldReload = !remindersLoaded ||
                pagerState.settledPage == Tab.REMINDERS.ordinal ||
                lastLoadedRemindersTrigger != remindersRefreshTrigger.intValue
            if (!shouldReload) return@LaunchedEffect
            lastLoadedRemindersTrigger = remindersRefreshTrigger.intValue
            ensureBackgroundThread {
                val reminders = getMessagesDB().RemindersDao().getAllReminders()
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        remindersStateList.clear()
                        remindersStateList.addAll(reminders)
                        remindersLoaded = true
                    }
                }
            }
        }

        BackHandler(enabled = selectedThreadIds.isNotEmpty() || isSearchOpen.value) {
            if (selectedThreadIds.isNotEmpty()) {
                selectedThreadIds.clear()
            } else {
                isSearchOpen.value = false
                lastSearchedText.value = ""
            }
        }

        // Compute list dynamically
        val sortedConversations = remember {
            derivedStateOf {
                val pinned = config.pinnedConversations
                conversationsStateList.sortedWith(
                    compareByDescending<Conversation> {
                        pinned.contains(it.threadId.toString())
                    }.thenByDescending { it.date }
                )
            }
        }

        // Compute list dynamically per tab inside HorizontalPager

        val hasUnreadPersonal = remember {
            derivedStateOf {
                sortedConversations.value.any { isPersonal(it) && isConversationUnread(it) }
            }
        }
        val hasUnreadFinancial = remember {
            derivedStateOf {
                sortedConversations.value.any { isFinancial(it) && isConversationUnread(it) }
            }
        }
        val hasUnreadOthers = remember {
            derivedStateOf {
                sortedConversations.value.any { !isPersonal(it) && !isFinancial(it) && isConversationUnread(it) }
            }
        }
        val hasUnreadReminders = remember {
            derivedStateOf {
                val reminderThreadIds = remindersStateList.mapNotNull { it.smsThreadId }.toSet()
                reminderThreadIds.isNotEmpty() && sortedConversations.value.any {
                    it.threadId in reminderThreadIds && isConversationUnread(it)
                }
            }
        }

        Scaffold(
            topBar = {
                if (selectedThreadIds.isEmpty()) {
                    MainSearchBar()
                } else {
                    SelectionTopBar(
                        selectedIds = selectedThreadIds,
                        onClose = { selectedThreadIds.clear() },
                        onDelete = {
                            val selectedConversations = conversationsStateList.filter { selectedThreadIds.contains(it.threadId) }
                            askConfirmDelete(selectedConversations) {
                                deleteThreads(selectedThreadIds.toList())
                                selectedThreadIds.clear()
                            }
                        },
                        onArchive = {
                            val selectedConversations = conversationsStateList.filter { selectedThreadIds.contains(it.threadId) }
                            askConfirmArchive(selectedConversations) {
                                archiveThreads(selectedThreadIds.toList())
                                selectedThreadIds.clear()
                            }
                        }
                    )
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp
                ) {
                    NavigationBarItem(
                        selected = currentTab == Tab.PERSONAL,
                        onClick = { navigateToTab(Tab.PERSONAL) },
                        icon = {
                            CategoryTabIcon(showUnreadDot = hasUnreadPersonal.value) {
                                Icon(Icons.Default.Person, contentDescription = getString(R.string.tab_personal))
                            }
                        },
                        label = { Text(getString(R.string.tab_personal), fontWeight = if (currentTab == Tab.PERSONAL) FontWeight.Bold else FontWeight.Normal) }
                    )
                    NavigationBarItem(
                        selected = currentTab == Tab.FINANCIAL,
                        onClick = { navigateToTab(Tab.FINANCIAL) },
                        icon = {
                            CategoryTabIcon(showUnreadDot = hasUnreadFinancial.value) {
                                Icon(painterResource(R.drawable.ic_tab_financial), contentDescription = getString(R.string.tab_financial), modifier = Modifier.size(24.dp))
                            }
                        },
                        label = { Text(getString(R.string.tab_financial), fontWeight = if (currentTab == Tab.FINANCIAL) FontWeight.Bold else FontWeight.Normal) }
                    )
                    NavigationBarItem(
                        selected = currentTab == Tab.OTHERS,
                        onClick = { navigateToTab(Tab.OTHERS) },
                        icon = {
                            CategoryTabIcon(showUnreadDot = hasUnreadOthers.value) {
                                Icon(painterResource(R.drawable.ic_tab_others), contentDescription = getString(R.string.tab_others), modifier = Modifier.size(24.dp))
                            }
                        },
                        label = { Text(getString(R.string.tab_others), fontWeight = if (currentTab == Tab.OTHERS) FontWeight.Bold else FontWeight.Normal) }
                    )
                    NavigationBarItem(
                        selected = currentTab == Tab.REMINDERS,
                        onClick = { navigateToTab(Tab.REMINDERS) },
                        icon = {
                            CategoryTabIcon(showUnreadDot = hasUnreadReminders.value) {
                                Icon(Icons.Default.Notifications, contentDescription = "Reminders")
                            }
                        },
                        label = { Text("Reminders", fontWeight = if (currentTab == Tab.REMINDERS) FontWeight.Bold else FontWeight.Normal) }
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { isMenuSheetOpen = true },
                        icon = { Icon(Icons.Default.Menu, contentDescription = getString(R.string.menu)) },
                        label = { Text(getString(R.string.menu)) }
                    )
                }
            },
            floatingActionButton = {
                if (currentTab == Tab.REMINDERS) {
                    FloatingActionButton(
                        onClick = { isAddReminderDialogOpen = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Reminder")
                    }
                } else {
                    FloatingActionButton(
                        onClick = { launchNewConversation() },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = getString(R.string.new_conversation))
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                if (isProgressLoading.value) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                } else {
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = selectedThreadIds.isEmpty(),
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val pageTab = Tab.entries[page]
                        val listState = when (pageTab) {
                            Tab.PERSONAL -> personalListState
                            Tab.FINANCIAL -> financialListState
                            Tab.OTHERS -> othersListState
                            Tab.REMINDERS -> remindersListState
                        }

                        if (pageTab == Tab.REMINDERS) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                if (remindersStateList.isEmpty()) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "No reminders yet",
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Reminders for bills, credit cards, recharges, and tickets from new SMS will appear here automatically.",
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(vertical = 8.dp)
                                    ) {
                                        items(
                                            items = remindersStateList,
                                            key = { it.id ?: "${it.title}_${it.dueDate}_${it.smsId}" }
                                        ) { reminder ->
                                            val sourceTitle = conversationsStateList.find { it.threadId == reminder.smsThreadId }?.title
                                            ReminderCard(
                                                reminder = reminder,
                                                sourceSender = sourceTitle,
                                                onClick = {
                                                    if (reminder.smsThreadId != null && reminder.smsThreadId > 0L) {
                                                        Intent(this@MainActivity, ThreadActivity::class.java).apply {
                                                            putExtra(THREAD_ID, reminder.smsThreadId)
                                                            putExtra(THREAD_TITLE, sourceTitle ?: reminder.title)
                                                            if (reminder.smsId != null && reminder.smsId > 0L) {
                                                                putExtra(SEARCHED_MESSAGE_ID, reminder.smsId)
                                                            }
                                                            startActivity(this)
                                                        }
                                                    }
                                                },
                                                onToggleCompleted = {
                                                    val reminderId = reminder.id ?: return@ReminderCard
                                                    val newCompleted = !reminder.isCompleted
                                                    ensureBackgroundThread {
                                                        getMessagesDB().RemindersDao().updateCompleted(reminderId, newCompleted)
                                                        val updated = getMessagesDB().RemindersDao().getAllReminders()
                                                        runOnUiThread {
                                                            if (!isFinishing && !isDestroyed) {
                                                                remindersStateList.clear()
                                                                remindersStateList.addAll(updated)
                                                            }
                                                        }
                                                    }
                                                },
                                                onDelete = {
                                                    val reminderId = reminder.id ?: return@ReminderCard
                                                    ensureBackgroundThread {
                                                        getMessagesDB().RemindersDao().deleteReminder(reminderId)
                                                        val updated = getMessagesDB().RemindersDao().getAllReminders()
                                                        runOnUiThread {
                                                            if (!isFinishing && !isDestroyed) {
                                                                remindersStateList.clear()
                                                                remindersStateList.addAll(updated)
                                                            }
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            val effectiveFilter = if (pageTab != Tab.PERSONAL &&
                                (currentFilter == ConversationFilter.FAVOURITES || currentFilter == ConversationFilter.GROUP)
                            ) {
                                ConversationFilter.ALL
                            } else {
                                currentFilter
                            }
                            val pageConversations = remember(pageTab, effectiveFilter) {
                                derivedStateOf {
                                    val base = when (pageTab) {
                                        Tab.PERSONAL -> sortedConversations.value.filter { isPersonal(it) }
                                        Tab.FINANCIAL -> sortedConversations.value.filter { isFinancial(it) }
                                        Tab.OTHERS -> sortedConversations.value.filter { !isPersonal(it) && !isFinancial(it) }
                                    }
                                    val pinned = config.pinnedConversations
                                    when (effectiveFilter) {
                                        ConversationFilter.ALL -> base
                                        ConversationFilter.UNREAD -> base.filter { isConversationUnread(it) }
                                        ConversationFilter.FAVOURITES -> base.filter { pinned.contains(it.threadId.toString()) }
                                        ConversationFilter.GROUP -> base.filter { it.isGroupConversation }
                                    }
                                }
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                CategoryFilterRow(
                                    currentTab = pageTab,
                                    selectedFilter = effectiveFilter,
                                    onFilterSelected = { currentFilter = it }
                                )

                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (pageConversations.value.isEmpty()) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(32.dp)
                                        ) {
                                            Text(
                                                text = getString(R.string.no_conversations_found),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Button(onClick = { launchNewConversation() }) {
                                                Text(getString(R.string.start_conversation))
                                            }
                                        }
                                    } else {
                                        LazyColumn(
                                            state = listState,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            items(pageConversations.value, key = { it.threadId }) { conversation ->
                                                ConversationListItem(
                                                    conversation = conversation,
                                                    isSelected = selectedThreadIds.contains(conversation.threadId),
                                                    onClick = {
                                                        if (selectedThreadIds.isNotEmpty()) {
                                                            if (selectedThreadIds.contains(conversation.threadId)) {
                                                                selectedThreadIds.remove(conversation.threadId)
                                                            } else {
                                                                selectedThreadIds.add(conversation.threadId)
                                                            }
                                                        } else {
                                                            handleConversationClick(conversation)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!selectedThreadIds.contains(conversation.threadId)) {
                                                            selectedThreadIds.add(conversation.threadId)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom sheet menu trigger
        if (isMenuSheetOpen) {
            ModalBottomSheet(
                onDismissRequest = { isMenuSheetOpen = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                ) {
                    ListItem(
                        headlineContent = { Text(getString(org.fossify.commons.R.string.settings)) },
                        leadingContent = { Icon(Icons.Default.Settings, contentDescription = null) },
                        modifier = Modifier.clickable {
                            isMenuSheetOpen = false
                            launchSettings()
                        }
                    )
                    if (config.isArchiveAvailable) {
                        ListItem(
                            headlineContent = { Text(getString(R.string.archived_conversations)) },
                            leadingContent = { Icon(Icons.Default.MailOutline, contentDescription = null) },
                            modifier = Modifier.clickable {
                                isMenuSheetOpen = false
                                launchArchivedConversations()
                            }
                        )
                    }
                    if (config.useRecycleBin) {
                        ListItem(
                            headlineContent = { Text(getString(org.fossify.commons.R.string.recycle_bin)) },
                            leadingContent = { Icon(Icons.Default.Delete, contentDescription = null) },
                            modifier = Modifier.clickable {
                                isMenuSheetOpen = false
                                launchRecycleBin()
                            }
                        )
                    }
                    ListItem(
                        headlineContent = { Text(getString(org.fossify.commons.R.string.about)) },
                        leadingContent = { Icon(Icons.Default.Info, contentDescription = null) },
                        modifier = Modifier.clickable {
                            isMenuSheetOpen = false
                            isAboutDialogOpen = true
                        }
                    )
                }
            }
        }

        if (isAboutDialogOpen) {
            AboutDialog(onDismiss = { isAboutDialogOpen = false })
        }

        if (isAddReminderDialogOpen) {
            AddReminderDialog(
                onDismiss = { isAddReminderDialogOpen = false },
                onConfirm = { title, dueDate, threadId ->
                    ensureBackgroundThread {
                        getMessagesDB().RemindersDao().insert(Reminder(title = title, dueDate = dueDate, smsThreadId = threadId))
                        val reminders = getMessagesDB().RemindersDao().getAllReminders()
                        runOnUiThread {
                            remindersStateList.clear()
                            remindersStateList.addAll(reminders)
                            isAddReminderDialogOpen = false
                        }
                    }
                }
            )
        }
    }

    @Composable
    private fun AboutDialog(onDismiss: () -> Unit) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = getString(R.string.app_launcher_name),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Independent SMS manager with smart categorization, quick OTP copy, and automatic bill and ticket reminders.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(getString(org.fossify.commons.R.string.ok))
                }
            }
        )
    }

    @Composable
    private fun AddReminderDialog(
        onDismiss: () -> Unit,
        onConfirm: (String, Long, Long?) -> Unit
    ) {
        var title by remember { mutableStateOf("") }
        var selectedDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var selectedThreadId by remember { mutableStateOf<Long?>(null) }
        var isThreadPickerOpen by remember { mutableStateOf(false) }

        val context = LocalContext.current
        val calendar = Calendar.getInstance()

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("New Reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    calendar.timeInMillis = selectedDate
                                    calendar.set(Calendar.YEAR, year)
                                    calendar.set(Calendar.MONTH, month)
                                    calendar.set(Calendar.DAY_OF_MONTH, day)
                                    selectedDate = calendar.timeInMillis
                                },
                                calendar.get(Calendar.YEAR),
                                calendar.get(Calendar.MONTH),
                                calendar.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val currentLocale = LocalConfiguration.current.locales[0]
                        val dateText = SimpleDateFormat("dd MMM yyyy", currentLocale).format(Date(selectedDate))
                        Text("Date: $dateText")
                    }

                    Button(
                        onClick = {
                            android.app.TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    calendar.timeInMillis = selectedDate
                                    calendar.set(Calendar.HOUR_OF_DAY, hour)
                                    calendar.set(Calendar.MINUTE, minute)
                                    selectedDate = calendar.timeInMillis
                                },
                                calendar.get(Calendar.HOUR_OF_DAY),
                                calendar.get(Calendar.MINUTE),
                                true
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val currentLocale = LocalConfiguration.current.locales[0]
                        val timeText = SimpleDateFormat("HH:mm", currentLocale).format(Date(selectedDate))
                        Text("Time: $timeText")
                    }

                    OutlinedButton(
                        onClick = { isThreadPickerOpen = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val thread = conversationsStateList.find { it.threadId == selectedThreadId }
                        Text(if (selectedThreadId == null) "Link Conversation (Optional)" else "Linked: ${thread?.title}")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onConfirm(title, selectedDate, selectedThreadId)
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        )

        if (isThreadPickerOpen) {
            AlertDialog(
                onDismissRequest = { isThreadPickerOpen = false },
                title = { Text("Select Conversation") },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                        items(conversationsStateList) { conversation ->
                            ListItem(
                                headlineContent = { Text(conversation.title) },
                                modifier = Modifier.clickable {
                                    selectedThreadId = conversation.threadId
                                    if (title.isEmpty()) title = "Reminder: ${conversation.title}"
                                    isThreadPickerOpen = false
                                }
                            )
                        }
                    }
                },
                confirmButton = {}
            )
        }
    }

    @Composable
    private fun CategoryTabIcon(
        showUnreadDot: Boolean,
        icon: @Composable () -> Unit
    ) {
        BadgedBox(
            badge = {
                if (showUnreadDot) {
                    Badge(containerColor = MaterialTheme.colorScheme.primary)
                }
            }
        ) {
            icon()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MainSearchBar() {
        var query by remember { mutableStateOf("") }
        val searchBarState = rememberSearchBarState()
        val scope = rememberCoroutineScope()
        val context = LocalContext.current

        val isExpanded = searchBarState.targetValue == SearchBarValue.Expanded

        // Sync external isSearchOpen with searchBarState
        LaunchedEffect(isExpanded) {
            isSearchOpen.value = isExpanded
            if (!isExpanded) {
                query = ""
                lastSearchedText.value = ""
                searchResultsStateList.clear()
            }
        }

        // Handle external requests to close search (e.g. from Activity.onBackPressed)
        LaunchedEffect(isSearchOpen.value) {
            if (!isSearchOpen.value && isExpanded) {
                searchBarState.animateToCollapsed()
            }
        }

        val inputField = @Composable {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = {
                    query = it
                    searchTextChanged(it)
                },
                onSearch = {
                    searchTextChanged(it)
                    scope.launch { searchBarState.animateToCollapsed() }
                },
                expanded = isExpanded,
                onExpandedChange = { expanded ->
                    scope.launch {
                        if (expanded) searchBarState.animateToExpanded() else searchBarState.animateToCollapsed()
                    }
                },
                placeholder = { Text("Search messages and contacts...") },
                leadingIcon = {
                    if (isExpanded) {
                        IconButton(onClick = {
                            scope.launch { searchBarState.animateToCollapsed() }
                        }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    } else {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            searchTextChanged("")
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SearchBar(
                state = searchBarState,
                inputField = inputField,
                modifier = Modifier.fillMaxWidth()
            )

            ExpandedFullScreenSearchBar(
                state = searchBarState,
                inputField = inputField,
            ) {
                if (query.length < 2) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = getString(org.fossify.commons.R.string.type_2_characters),
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (searchResultsStateList.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = getString(org.fossify.commons.R.string.no_items_found),
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val photoUriByThreadId by remember {
                        derivedStateOf {
                            conversationsStateList.associate { it.threadId to it.photoUri }
                        }
                    }
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(searchResultsStateList) { result ->
                            SearchResultItem(
                                result = result,
                                fallbackPhotoUri = photoUriByThreadId[result.threadId].orEmpty(),
                            ) {
                                scope.launch { searchBarState.animateToCollapsed() }
                                Intent(context, ThreadActivity::class.java).apply {
                                    putExtra(THREAD_ID, result.threadId)
                                    putExtra(THREAD_TITLE, result.title)
                                    putExtra(SEARCHED_MESSAGE_ID, result.messageId)
                                    context.startActivity(this)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun CategoryFilterRow(
        currentTab: Tab,
        selectedFilter: ConversationFilter,
        onFilterSelected: (ConversationFilter) -> Unit
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedFilter == ConversationFilter.ALL,
                    onClick = { onFilterSelected(ConversationFilter.ALL) },
                    label = { Text("All") }
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == ConversationFilter.UNREAD,
                    onClick = { onFilterSelected(ConversationFilter.UNREAD) },
                    label = { Text("Unread") }
                )
            }
            if (currentTab == Tab.PERSONAL) {
                item {
                    FilterChip(
                        selected = selectedFilter == ConversationFilter.FAVOURITES,
                        onClick = { onFilterSelected(ConversationFilter.FAVOURITES) },
                        label = { Text("Favourites") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == ConversationFilter.GROUP,
                        onClick = { onFilterSelected(ConversationFilter.GROUP) },
                        label = { Text("Groups") }
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun SelectionTopBar(
        selectedIds: List<Long>,
        onClose: () -> Unit,
        onDelete: () -> Unit,
        onArchive: () -> Unit
    ) {
        TopAppBar(
            title = { Text(text = "${selectedIds.size}") },
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close selection")
                }
            },
            actions = {
                IconButton(onClick = onArchive) {
                    Icon(painterResource(R.drawable.ic_archive_vector), contentDescription = "Archive")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        )
    }

    private fun askConfirmDelete(conversations: List<Conversation>, callback: () -> Unit) {
        val itemsCnt = conversations.size
        val items = resources.getQuantityString(R.plurals.delete_conversations, itemsCnt, itemsCnt)

        val baseString = org.fossify.commons.R.string.deletion_confirmation
        val question = String.format(resources.getString(baseString), items)

        ConfirmationDialog(this, question) {
            callback()
        }
    }

    private fun askConfirmArchive(conversations: List<Conversation>, callback: () -> Unit) {
        val itemsCnt = conversations.size
        val items = resources.getQuantityString(R.plurals.delete_conversations, itemsCnt, itemsCnt)

        val baseString = R.string.archive_confirmation
        val question = String.format(resources.getString(baseString), items)

        ConfirmationDialog(this, question) {
            callback()
        }
    }

    private fun deleteThreads(threadIds: List<Long>) {
        ensureBackgroundThread {
            threadIds.forEach {
                deleteConversation(it)
                notificationManager.cancel(it.hashCode())
            }
            runOnUiThread {
                conversationsStateList.removeAll { threadIds.contains(it.threadId) }
                allLoadedConversations.removeAll { threadIds.contains(it.threadId) }
            }
        }
    }

    private fun archiveThreads(threadIds: List<Long>) {
        ensureBackgroundThread {
            threadIds.forEach {
                updateConversationArchivedStatus(it, true)
                notificationManager.cancel(it.hashCode())
            }
            runOnUiThread {
                conversationsStateList.removeAll { threadIds.contains(it.threadId) }
                allLoadedConversations.removeAll { threadIds.contains(it.threadId) }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun ConversationListItem(
        conversation: Conversation,
        isSelected: Boolean,
        onClick: () -> Unit,
        onLongClick: () -> Unit
    ) {
        val isPinned = remember(conversation.threadId) {
            config.pinnedConversations.contains(conversation.threadId.toString())
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar image
            val avatarKey = conversation.title.ifBlank {
                conversation.phoneNumber.ifBlank { conversation.threadId.toString() }
            }
            ContactAvatar(
                photoUri = conversation.photoUri,
                avatarKey = avatarKey,
                isGroup = conversation.isGroupConversation,
                refreshKey = avatarRefreshKey.intValue,
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    val timeStr = remember(conversation.date) {
                        (conversation.date * 1000L).formatDateOrTime(
                            context = this@MainActivity,
                            hideTimeOnOtherDays = true,
                            showCurrentYear = true
                        )
                    }

                    Text(
                        text = timeStr,
                        fontSize = 12.sp,
                        color = if (isConversationUnread(conversation)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.snippet,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isPinned) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = "Pinned",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        if (isConversationUnread(conversation)) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = conversation.unreadCount.toString(),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ReminderCard(
        reminder: Reminder,
        sourceSender: String?,
        onClick: () -> Unit,
        onToggleCompleted: () -> Unit,
        onDelete: () -> Unit
    ) {
        val dateStr = remember(reminder.dueDate) {
            SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()).format(Date(reminder.dueDate))
        }

        val lowerTitle = remember(reminder.title) { reminder.title.lowercase(Locale.ENGLISH) }
        val categoryIcon = remember(lowerTitle) {
            fun hasWord(word: String): Boolean =
                Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(lowerTitle)

            when {
                lowerTitle.contains("credit card") -> Icons.Default.CreditCard
                lowerTitle.contains("broadband") || lowerTitle.contains("fiber") || lowerTitle.contains("wifi") || lowerTitle.contains("internet") -> Icons.Default.Wifi
                lowerTitle.contains("mobile") || lowerTitle.contains("recharge") || hasWord("plan") -> Icons.Default.PhoneAndroid
                lowerTitle.contains("electricity") || hasWord("power") -> Icons.Default.Bolt
                hasWord("gas") -> Icons.Default.LocalGasStation
                hasWord("water") -> Icons.Default.WaterDrop
                hasWord("dth") || hasWord("tv") -> Icons.Default.Tv
                lowerTitle.contains("insurance") || hasWord("emi") || hasWord("loan") -> Icons.Default.AccountBalance
                lowerTitle.contains("ksrtc") || hasWord("bus") -> Icons.Default.DirectionsBus
                lowerTitle.contains("train") || hasWord("pnr") -> Icons.Default.Train
                lowerTitle.contains("movie") -> Icons.Default.Movie
                else -> Icons.Default.Notifications
            }
        }

        val status = remember(reminder.dueDate, reminder.isCompleted) {
            if (reminder.isCompleted) {
                "Completed"
            } else {
                val now = System.currentTimeMillis()
                val dueCal = Calendar.getInstance().apply { timeInMillis = reminder.dueDate }
                val todayCal = Calendar.getInstance().apply { timeInMillis = now }
                val sameDay = dueCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
                    dueCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
                val tomorrowCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                val isTomorrow = dueCal.get(Calendar.YEAR) == tomorrowCal.get(Calendar.YEAR) &&
                    dueCal.get(Calendar.DAY_OF_YEAR) == tomorrowCal.get(Calendar.DAY_OF_YEAR)

                when {
                    reminder.dueDate < now && !sameDay -> "Overdue"
                    sameDay -> if (reminder.dueDate < now) "Due Today" else "Today"
                    isTomorrow -> "Tomorrow"
                    else -> "Upcoming"
                }
            }
        }

        val statusContainerColor = when (status) {
            "Completed" -> MaterialTheme.colorScheme.surfaceVariant
            "Overdue" -> MaterialTheme.colorScheme.errorContainer
            "Due Today", "Today" -> MaterialTheme.colorScheme.primaryContainer
            "Tomorrow" -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
        }
        val statusContentColor = when (status) {
            "Completed" -> MaterialTheme.colorScheme.onSurfaceVariant
            "Overdue" -> MaterialTheme.colorScheme.onErrorContainer
            "Due Today", "Today" -> MaterialTheme.colorScheme.onPrimaryContainer
            "Tomorrow" -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

        val hasLinkedSms = reminder.smsThreadId != null && reminder.smsThreadId > 0L

        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .alpha(if (reminder.isCompleted) 0.72f else 1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
            onClick = { if (hasLinkedSms) onClick() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (reminder.isCompleted) MaterialTheme.colorScheme.surfaceVariant
                                else MaterialTheme.colorScheme.secondaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryIcon,
                            contentDescription = null,
                            tint = if (reminder.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = reminder.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = dateStr,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleCompleted,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (reminder.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (reminder.isCompleted) "Mark as pending" else "Mark as completed",
                            tint = if (reminder.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete reminder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = statusContainerColor,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = status,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusContentColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        if (reminder.isAutoGenerated) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "Auto",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (hasLinkedSms) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onClick() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (!sourceSender.isNullOrBlank()) "$sourceSender · View SMS" else "View SMS",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 170.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SearchResultItem(
        result: SearchResult,
        fallbackPhotoUri: String = "",
        onClick: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val avatarKey = result.title.ifBlank { result.threadId.toString() }
            val effectivePhotoUri = result.photoUri.ifBlank { fallbackPhotoUri }
            ContactAvatar(
                photoUri = effectivePhotoUri,
                avatarKey = avatarKey,
                size = 48.dp,
                iconSize = 24.dp,
                refreshKey = avatarRefreshKey.intValue,
                fallbackIcon = Icons.Default.MailOutline,
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = result.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = result.date,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = result.snippet,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
